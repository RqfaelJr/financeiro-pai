package junior.rafael.financeiro.service;

import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;
import jakarta.persistence.criteria.Subquery;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.exception.RecursoNaoEncontradoException;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.LancamentoRepository;
import junior.rafael.financeiro.repository.PeriodoFechadoRepository;
import junior.rafael.financeiro.request.EstornoRequest;
import junior.rafael.financeiro.request.FiltroLancamentos;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.Normalizer;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LancamentoService {

    private final LancamentoRepository lancamentoRepository;
    private final ContaRepository contaRepository;
    private final ContratoPassivoRepository contratoRepository;
    private final PeriodoFechadoRepository periodoRepository;

    /** Do mais recente para o mais antigo. Período, titular e conta filtram no banco; o texto, aqui. */
    @Transactional(readOnly = true)
    public List<Lancamento> listar(FiltroLancamentos filtro) {
        Specification<Lancamento> spec = (raiz, consulta, cb) -> {
            List<Predicate> condicoes = new ArrayList<>();
            if (filtro.inicio() != null) {
                condicoes.add(cb.greaterThanOrEqualTo(raiz.get("data"), filtro.inicio()));
            }
            if (filtro.fim() != null) {
                condicoes.add(cb.lessThanOrEqualTo(raiz.get("data"), filtro.fim()));
            }
            if (filtro.titularidade() != null) {
                condicoes.add(cb.equal(raiz.get("titularidade"), filtro.titularidade()));
            }
            if (filtro.contaId() != null) {
                String codigo = contaRepository.findById(filtro.contaId())
                        .orElseThrow(() -> new RecursoNaoEncontradoException("Conta " + filtro.contaId() + " não encontrada"))
                        .getCodigo();
                Subquery<Long> partidas = consulta.subquery(Long.class);
                Root<Partida> p = partidas.from(Partida.class);
                List<Predicate> naConta = new ArrayList<>(List.of(
                        cb.equal(p.get("lancamento"), raiz),
                        cb.or(cb.equal(p.get("conta").get("codigo"), codigo), cb.like(p.get("conta").get("codigo"), codigo + ".%"))));
                if (filtro.lado() != null) {
                    naConta.add(cb.equal(p.get("natureza"), filtro.lado()));
                }
                condicoes.add(cb.exists(partidas.select(p.get("id")).where(naConta.toArray(Predicate[]::new))));
            }
            return cb.and(condicoes.toArray(Predicate[]::new));
        };
        List<String> palavras = palavras(filtro.texto());
        return lancamentoRepository.findAll(spec, Sort.by(Sort.Order.desc("data"), Sort.Order.desc("id"))).stream()
                .filter(l -> {
                    String alvo = normalizar(Objects.requireNonNullElse(l.getHistorico(), "") + " "
                            + Objects.requireNonNullElse(l.getCategoria(), ""));
                    return palavras.stream().allMatch(alvo::contains);
                })
                .toList();
    }

    private static List<String> palavras(String texto) {
        if (texto == null || texto.isBlank()) {
            return List.of();
        }
        return List.of(normalizar(texto).trim().split("\\s+"));
    }

    private static String normalizar(String texto) {
        return Normalizer.normalize(texto, Normalizer.Form.NFD).replaceAll("\\p{M}", "").toLowerCase(Locale.ROOT);
    }

    @Transactional
    public Lancamento criar(LancamentoRequest request) {
        return criar(request, OrigemLancamento.MANUAL);
    }

    @Transactional
    public Lancamento criar(LancamentoRequest request, OrigemLancamento origem) {
        if (request.idExterno() != null && lancamentoRepository.existsByIdExterno(request.idExterno())) {
            throw new RegraContabilException("ID_EXTERNO_DUPLICADO",
                    "Já existe um lançamento com idExterno " + request.idExterno());
        }
        Lancamento lancamento = new Lancamento();
        lancamento.setIdExterno(request.idExterno());
        lancamento.setOrigem(origem);
        preencher(lancamento, request, Set.of());
        return lancamentoRepository.save(lancamento);
    }

    @Transactional
    public Lancamento editar(Long id, LancamentoRequest request) {
        Lancamento lancamento = buscar(id);
        exigirAlteravel(lancamento);
        preencher(lancamento, request, contasUsadas(lancamento));
        // Grava já a troca de partidas: sem isso, uma segunda edição na mesma transação (ex.: regravar a abertura
        // de novo) deixava as partidas da primeira órfãs no banco, duplicando saldos
        lancamentoRepository.flush();
        return lancamento;
    }

    /**
     * Marca (ou desmarca) o lançamento como conferido com o extrato. É só controle: não mexe em partidas, mas segue a
     * trava do mês fechado para o histórico conciliado não mudar depois do fechamento.
     */
    @Transactional
    public Lancamento conciliar(Long id, boolean conciliado) {
        Lancamento lancamento = buscar(id);
        exigirMesAberto(lancamento.getData());
        lancamento.setConciliadoEm(conciliado ? java.time.LocalDateTime.now() : null);
        return lancamento;
    }

    /** Excluir um pagamento de parcela devolve a parcela ao contrato, como o estorno. */
    @Transactional
    public void excluir(Long id) {
        Lancamento lancamento = buscar(id);
        exigirAlteravel(lancamento);
        if (lancamento.getOrigem() == OrigemLancamento.PAGAMENTO_PARCELA) {
            devolverParcela(lancamento);
        }
        lancamentoRepository.delete(lancamento);
    }

    /**
     * Retificação de lançamento (inclusive de mês fechado): um lançamento novo, num mês aberto, com as mesmas
     * partidas em sentido inverso e ligado ao original. Cada lançamento é estornado no máximo uma vez.
     */
    @Transactional
    public Lancamento estornar(Long id, EstornoRequest request) {
        Lancamento original = buscar(id);
        if (original.getOrigem() == OrigemLancamento.ESTORNO) {
            throw new RegraContabilException("ESTORNO_DE_ESTORNO", "Um estorno não é estornado: lance de novo o valor correto");
        }
        if (original.getOrigem() == OrigemLancamento.ABERTURA) {
            throw new RegraContabilException("ESTORNO_INVALIDO",
                    "A abertura não é estornada: reabra janeiro/2027 e ajuste o saldo inicial");
        }
        if (lancamentoRepository.existsByEstornoDe(original)) {
            throw new RegraContabilException("JA_ESTORNADO", "Este lançamento já foi estornado");
        }
        if (request == null || request.motivo() == null || request.motivo().isBlank()) {
            throw new RegraContabilException("MOTIVO_OBRIGATORIO", "Informe o motivo do estorno");
        }
        if (request.data() == null || request.data().isBefore(original.getData())) {
            throw new RegraContabilException("DATA_ESTORNO_INVALIDA", "O estorno é datado no dia do lançamento original ou depois");
        }
        List<PartidaRequest> invertidas = original.getPartidas().stream()
                .map(p -> new PartidaRequest(p.getConta().getId(), p.getNatureza() == Natureza.D ? Natureza.C : Natureza.D,
                        p.getValor(), p.getContrato() == null ? null : p.getContrato().getId()))
                .toList();
        String historico = "Estorno: " + Objects.requireNonNullElse(original.getHistorico(), "lançamento " + id)
                + " — " + request.motivo().trim();
        Lancamento estorno = new Lancamento();
        estorno.setOrigem(OrigemLancamento.ESTORNO);
        estorno.setEstornoDe(original);
        original.getEstornos().add(estorno);
        preencher(estorno, new LancamentoRequest(request.data(), historico, original.getTitularidade(),
                original.getCategoria(), null, invertidas), contasUsadas(original));
        if (original.getOrigem() == OrigemLancamento.PAGAMENTO_PARCELA) {
            devolverParcela(original);
        }
        return lancamentoRepository.save(estorno);
    }

    /** Mês fechado, estorno e lançamento já estornado não mudam: a correção é por estorno ou reabertura. */
    private void exigirAlteravel(Lancamento lancamento) {
        exigirMesAberto(lancamento.getData());
        if (lancamento.getOrigem() == OrigemLancamento.ESTORNO) {
            throw new RegraContabilException("LANCAMENTO_ESTORNADO", "Um estorno não é editado nem excluído");
        }
        if (lancamentoRepository.existsByEstornoDe(lancamento)) {
            throw new RegraContabilException("LANCAMENTO_ESTORNADO", "Lançamento estornado não é editado nem excluído");
        }
    }

    private void exigirMesAberto(LocalDate data) {
        if (periodoRepository.existsByCompetencia(data.withDayOfMonth(1))) {
            throw new RegraContabilException("PERIODO_FECHADO", String.format(
                    "O mês %02d/%d está fechado: corrija por estorno num mês aberto ou reabra o mês com justificativa",
                    data.getMonthValue(), data.getYear()));
        }
    }

    private void devolverParcela(Lancamento pagamento) {
        pagamento.getPartidas().stream()
                .map(Partida::getContrato)
                .filter(Objects::nonNull)
                .findFirst()
                .filter(c -> c.getParcelasAVencer() != null)
                .ifPresent(c -> c.setParcelasAVencer(c.getParcelasAVencer() + 1));
    }

    /** Conta inativada depois do lançamento continua aceita nele; só não entra em lançamento novo. */
    private static Set<Long> contasUsadas(Lancamento lancamento) {
        return lancamento.getPartidas().stream().map(p -> p.getConta().getId()).collect(Collectors.toSet());
    }

    private Lancamento buscar(Long id) {
        return lancamentoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Lançamento " + id + " não encontrado"));
    }

    private void preencher(Lancamento lancamento, LancamentoRequest request, Set<Long> contasJaUsadas) {
        if (request.data() == null || request.titularidade() == null) {
            throw new RegraContabilException("CAMPO_OBRIGATORIO", "Data e titularidade são obrigatórias");
        }
        exigirMesAberto(request.data());
        List<Partida> partidas = montarPartidas(request.partidas(), contasJaUsadas);
        lancamento.setData(request.data());
        lancamento.setHistorico(request.historico());
        lancamento.setTitularidade(request.titularidade());
        lancamento.setCategoria(request.categoria());
        lancamento.substituirPartidas(partidas);
    }

    private List<Partida> montarPartidas(List<PartidaRequest> requests, Set<Long> contasJaUsadas) {
        List<PartidaRequest> linhas = Objects.requireNonNullElse(requests, List.of());

        if (linhas.stream().anyMatch(p -> p.valor() == null || p.valor().signum() <= 0)) {
            throw new RegraContabilException("VALOR_INVALIDO", "Todo valor de partida deve ser maior que zero");
        }
        if (linhas.stream().anyMatch(p -> p.valor().stripTrailingZeros().scale() > 2)) {
            throw new RegraContabilException("VALOR_INVALIDO", "Valores de partida têm no máximo duas casas decimais");
        }
        boolean temDebito = linhas.stream().anyMatch(p -> p.natureza() == Natureza.D);
        boolean temCredito = linhas.stream().anyMatch(p -> p.natureza() == Natureza.C);
        if (!temDebito || !temCredito) {
            throw new RegraContabilException("PARTIDAS_INCOMPLETAS",
                    "O lançamento precisa de pelo menos um débito e um crédito");
        }

        List<Partida> partidas = linhas.stream()
                .map(p -> {
                    Conta conta = contaLancavel(p.contaId(), contasJaUsadas);
                    return new Partida(conta, p.natureza(), p.valor(), contrato(p.contratoId(), conta, contasJaUsadas));
                })
                .toList();

        BigDecimal debitos = soma(partidas, Natureza.D);
        BigDecimal creditos = soma(partidas, Natureza.C);
        if (debitos.compareTo(creditos) != 0) {
            throw new RegraContabilException("PARTIDAS_DESBALANCEADAS",
                    "Soma dos débitos (" + debitos + ") difere da soma dos créditos (" + creditos + ")");
        }
        return partidas;
    }

    private Conta contaLancavel(Long contaId, Set<Long> contasJaUsadas) {
        Conta conta = contaRepository.findById(contaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta " + contaId + " não encontrada"));
        if (!conta.isLancavel() && !(conta.getTipo() == TipoConta.ANALITICA && contasJaUsadas.contains(conta.getId()))) {
            throw new RegraContabilException("CONTA_NAO_LANCAVEL",
                    "A conta " + conta.getCodigo() + " não recebe lançamentos (sintética ou inativa)");
        }
        return conta;
    }

    /** A partida vinculada fica na conta atual do contrato (ou, numa edição, na conta em que já estava). */
    private ContratoPassivo contrato(Long contratoId, Conta conta, Set<Long> contasJaUsadas) {
        if (contratoId == null) {
            return null;
        }
        ContratoPassivo contrato = contratoRepository.findById(contratoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Contrato " + contratoId + " não encontrado"));
        boolean naContaDoContrato = contrato.getConta().getId().equals(conta.getId());
        if (!naContaDoContrato && !(conta.isDividaContratual() && contasJaUsadas.contains(conta.getId()))) {
            throw new RegraContabilException("CONTRATO_EM_CONTA_INVALIDA",
                    "Partida vinculada ao contrato " + contrato.getCredor() + " precisa estar na conta dele ("
                            + contrato.getConta().getCodigo() + "), não em " + conta.getCodigo());
        }
        return contrato;
    }

    private static BigDecimal soma(List<Partida> partidas, Natureza natureza) {
        return partidas.stream()
                .filter(p -> p.getNatureza() == natureza)
                .map(Partida::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
