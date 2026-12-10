package junior.rafael.financeiro.service;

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
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class LancamentoService {

    private final LancamentoRepository lancamentoRepository;
    private final ContaRepository contaRepository;
    private final ContratoPassivoRepository contratoRepository;

    @Transactional(readOnly = true)
    public List<Lancamento> listar() {
        return lancamentoRepository.findAllByOrderByDataDescIdDesc();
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
        // Conta inativada depois do lançamento continua aceita nele; só não entra em lançamento novo
        Set<Long> contasJaUsadas = lancamento.getPartidas().stream().map(p -> p.getConta().getId()).collect(Collectors.toSet());
        preencher(lancamento, request, contasJaUsadas);
        return lancamento;
    }

    @Transactional
    public void excluir(Long id) {
        lancamentoRepository.delete(buscar(id));
    }

    private Lancamento buscar(Long id) {
        return lancamentoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Lançamento " + id + " não encontrado"));
    }

    private void preencher(Lancamento lancamento, LancamentoRequest request, Set<Long> contasJaUsadas) {
        if (request.data() == null || request.titularidade() == null) {
            throw new RegraContabilException("CAMPO_OBRIGATORIO", "Data e titularidade são obrigatórias");
        }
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
        if (!naContaDoContrato && !(conta.isPassivoExigivel() && contasJaUsadas.contains(conta.getId()))) {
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
