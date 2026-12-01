package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.exception.RecursoNaoEncontradoException;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.request.AjusteContratoRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PagamentoParcelaRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.AvalancheResponse;
import junior.rafael.financeiro.response.ContratoResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ContratoService {

    /** Data-base da carga inicial: contratos posteriores são "novos parcelamentos" para a Norma 1. */
    public static final LocalDate DATA_CARGA = LocalDate.of(2027, 1, 1);

    static final String CONTA_JUROS = "3.5.1.01";
    static final String CONTA_DESCONTOS = "4.3.2.01";

    private final ContratoPassivoRepository contratoRepository;
    private final PartidaRepository partidaRepository;
    private final ContaService contaService;
    private final LancamentoService lancamentoService;

    @Transactional(readOnly = true)
    public List<ContratoResponse> listar() {
        return contratoRepository.findAll().stream().map(this::response).toList();
    }

    @Transactional
    public ContratoPassivo criar(ContratoRequest request) {
        LocalDate dataContratacao = request.dataContratacao() == null ? DATA_CARGA : request.dataContratacao();
        if (dataContratacao.isAfter(DATA_CARGA) && isBlank(request.justificativaNorma1())) {
            throw new RegraContabilException("NORMA_1_SEM_ORCAMENTO",
                    "Norma 1: novo parcelamento fora do orçamento aprovado exige justificativa");
        }
        ContratoPassivo contrato = new ContratoPassivo(request.saldoDevedorInicial());
        contrato.setDataContratacao(dataContratacao);
        contrato.setJustificativaNorma1(request.justificativaNorma1());
        preencher(contrato, request);
        return contratoRepository.save(contrato);
    }

    /** Altera os dados cadastrais; o saldo devedor inicial nunca muda depois de criado. */
    @Transactional
    public ContratoPassivo editar(Long id, ContratoRequest request) {
        ContratoPassivo contrato = buscar(id);
        preencher(contrato, request);
        return contrato;
    }

    @Transactional(readOnly = true)
    public BigDecimal saldoAtual(ContratoPassivo contrato) {
        return contrato.getSaldoDevedorInicial().add(partidaRepository.creditosMenosDebitos(contrato, Natureza.D));
    }

    /** Juros = saldo atual × taxa mensal; amortização = parcela − juros. */
    @Transactional(readOnly = true)
    public PagamentoParcelaRequest sugerirPagamento(Long id, LocalDate data, Long contaPagamentoId) {
        ContratoPassivo contrato = buscar(id);
        BigDecimal juros = jurosDoMes(contrato);
        return new PagamentoParcelaRequest(data, contaPagamentoId, juros, contrato.getValorParcela().subtract(juros));
    }

    @Transactional
    public Lancamento pagarParcela(Long id, PagamentoParcelaRequest request) {
        ContratoPassivo contrato = buscar(id);
        BigDecimal juros = request.juros() != null ? request.juros() : jurosDoMes(contrato);
        BigDecimal amortizacao = request.amortizacao() != null
                ? request.amortizacao()
                : contrato.getValorParcela().subtract(juros);
        if (amortizacao.signum() <= 0) {
            throw new RegraContabilException("AMORTIZACAO_INVALIDA",
                    "A parcela não cobre os juros do mês; informe juros e amortização manualmente");
        }
        Conta contaJuros = contaService.obterOuCriar(CONTA_JUROS, "Juros, Encargos Financeiros e IOF", ClassificacaoDfc.OPERACIONAL);

        List<PartidaRequest> partidas = new java.util.ArrayList<>();
        partidas.add(new PartidaRequest(contrato.getConta().getId(), Natureza.D, amortizacao, contrato.getId()));
        if (juros.signum() > 0) {
            partidas.add(new PartidaRequest(contaJuros.getId(), Natureza.D, juros));
        }
        partidas.add(new PartidaRequest(request.contaPagamentoId(), Natureza.C, amortizacao.add(juros)));

        Lancamento lancamento = lancamentoService.criar(new LancamentoRequest(request.data(),
                "Parcela " + contrato.getCredor(), contrato.getTitularidade(), "Parcela de dívida", null, partidas),
                OrigemLancamento.PAGAMENTO_PARCELA);

        if (contrato.getParcelasAVencer() != null && contrato.getParcelasAVencer() > 0) {
            contrato.setParcelasAVencer(contrato.getParcelasAVencer() - 1);
        }
        return lancamento;
    }

    @Transactional
    public Lancamento ajustar(Long id, AjusteContratoRequest request) {
        ContratoPassivo contrato = buscar(id);
        Long contaContrato = contrato.getConta().getId();
        List<PartidaRequest> partidas = switch (request.tipo()) {
            case JUROS_INCORPORADOS -> {
                Conta juros = contaService.obterOuCriar(CONTA_JUROS, "Juros, Encargos Financeiros e IOF", ClassificacaoDfc.OPERACIONAL);
                yield List.of(
                        new PartidaRequest(juros.getId(), Natureza.D, valorPositivo(request)),
                        new PartidaRequest(contaContrato, Natureza.C, valorPositivo(request), contrato.getId()));
            }
            case DESAGIO -> {
                Conta descontos = contaService.obterOuCriar(CONTA_DESCONTOS, "Descontos Obtidos em Acordos", ClassificacaoDfc.NAO_SE_APLICA);
                yield List.of(
                        new PartidaRequest(contaContrato, Natureza.D, valorPositivo(request), contrato.getId()),
                        new PartidaRequest(descontos.getId(), Natureza.C, valorPositivo(request)));
            }
            case RECLASSIFICACAO -> {
                Conta destino = contaDePassivo(request.contaDestinoId());
                BigDecimal saldo = saldoAtual(contrato);
                contrato.setConta(destino);
                yield List.of(
                        new PartidaRequest(contaContrato, Natureza.D, saldo, contrato.getId()),
                        new PartidaRequest(destino.getId(), Natureza.C, saldo, contrato.getId()));
            }
        };
        String historico = "Ajuste " + request.tipo() + " — " + contrato.getCredor()
                + (isBlank(request.motivo()) ? "" : ": " + request.motivo());
        return lancamentoService.criar(new LancamentoRequest(request.data(), historico, contrato.getTitularidade(),
                "Ajuste de contrato", null, partidas), OrigemLancamento.AJUSTE_CONTRATO);
    }

    @Transactional(readOnly = true)
    public AvalancheResponse avalanche(LocalDate referencia) {
        List<ContratoPassivo> contratos = contratoRepository.findAll();
        List<ContratoResponse> ativos = contratos.stream()
                .filter(c -> c.ativoEm(referencia))
                .sorted(Comparator.comparing(ContratoPassivo::getTaxaMensal, Comparator.nullsLast(Comparator.reverseOrder())))
                .map(this::response)
                .toList();
        List<ContratoResponse> carencia = contratos.stream()
                .filter(c -> c.getStatus() == StatusContrato.CARENCIA_FUTURA && !c.ativoEm(referencia))
                .map(this::response)
                .toList();
        List<ContratoResponse> atrasados = contratos.stream()
                .filter(c -> c.getStatus() == StatusContrato.ATRASADO_ACORDO)
                .map(this::response)
                .toList();
        return new AvalancheResponse(ativos, carencia, atrasados);
    }

    public ContratoResponse response(ContratoPassivo contrato) {
        return ContratoResponse.of(contrato, saldoAtual(contrato));
    }

    public ContratoPassivo buscar(Long id) {
        return contratoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Contrato " + id + " não encontrado"));
    }

    private void preencher(ContratoPassivo contrato, ContratoRequest request) {
        contrato.setCredor(request.credor());
        contrato.setNumeroContrato(request.numeroContrato());
        contrato.setConta(contaDePassivo(request.contaId()));
        contrato.setTitularidade(request.titularidade());
        contrato.setValorOriginal(request.valorOriginal());
        contrato.setValorParcela(request.valorParcela());
        contrato.setParcelasAVencer(request.parcelasAVencer());
        contrato.setTaxaMensal(request.taxaMensal());
        contrato.setInicioCarencia(request.inicioCarencia());
        contrato.setStatus(request.status());
    }

    private Conta contaDePassivo(Long contaId) {
        Conta conta = contaService.buscar(contaId);
        boolean exigivel = conta.getCodigo().startsWith("2.1.") || conta.getCodigo().startsWith("2.2.");
        if (!exigivel || !conta.isLancavel()) {
            throw new RegraContabilException("CONTA_CONTRATO_INVALIDA",
                    "Contrato precisa de uma conta analítica ativa de passivo exigível (2.1 ou 2.2), não " + conta.getCodigo());
        }
        return conta;
    }

    private BigDecimal jurosDoMes(ContratoPassivo contrato) {
        BigDecimal taxa = contrato.getTaxaMensal() == null ? BigDecimal.ZERO : contrato.getTaxaMensal();
        return saldoAtual(contrato).multiply(taxa).divide(BigDecimal.valueOf(100), 2, RoundingMode.HALF_EVEN);
    }

    private static BigDecimal valorPositivo(AjusteContratoRequest request) {
        if (request.valor() == null || request.valor().signum() <= 0) {
            throw new RegraContabilException("VALOR_INVALIDO", "Informe um valor de ajuste maior que zero");
        }
        return request.valor();
    }

    private static boolean isBlank(String s) {
        return s == null || s.isBlank();
    }
}
