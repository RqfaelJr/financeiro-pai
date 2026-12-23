package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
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

    static final String CONTA_JUROS = "3.6.2.01";
    static final String CONTA_DESCONTOS = "4.3.2.01";
    static final String CONTA_BANCO = "1.1.1.01";
    static final String CONTA_FOLHA = "1.1.3.01";
    /** Cartões de crédito: contrato novo aqui é compra parcelada (Norma 1). */
    static final String CARTOES = "2.1.2.";

    private final ContratoPassivoRepository contratoRepository;
    private final PartidaRepository partidaRepository;
    private final ContaService contaService;
    private final LancamentoService lancamentoService;
    private final AberturaService aberturaService;
    private final OrcamentoService orcamentoService;

    @Transactional(readOnly = true)
    public List<ContratoResponse> listar() {
        return contratoRepository.findAll().stream().map(this::response).toList();
    }

    /**
     * Contrato da carga (contratado até 01/01/2027): o saldo devedor inicial entra na abertura do titular.
     * Contrato posterior: nasce sem saldo digitado, de um lançamento contra a conta de contrapartida.
     */
    @Transactional
    public ContratoPassivo criar(ContratoRequest request) {
        LocalDate dataContratacao = request.dataContratacao();
        if (dataContratacao == null) {
            throw new RegraContabilException("CAMPO_OBRIGATORIO", "Informe a data da contratação");
        }
        boolean posteriorACarga = dataContratacao.isAfter(DATA_CARGA);
        Conta conta = contaDePassivo(request.contaId());
        if (posteriorACarga && isBlank(request.justificativaNorma1())) {
            exigirRespaldoNorma1(conta, request.valorParcela(), dataContratacao);
        }
        if (posteriorACarga && request.contaContrapartidaId() == null) {
            throw new RegraContabilException("CONTRAPARTIDA_OBRIGATORIA",
                    "Contrato posterior à carga precisa da conta que recebe o valor contratado");
        }
        if (request.saldoDevedorInicial() == null || request.saldoDevedorInicial().signum() < 0
                || (posteriorACarga && request.saldoDevedorInicial().signum() == 0)) {
            throw new RegraContabilException("VALOR_INVALIDO", "Informe o saldo devedor do contrato");
        }
        ContratoPassivo contrato = new ContratoPassivo(posteriorACarga ? BigDecimal.ZERO : request.saldoDevedorInicial(), conta);
        contrato.setDataContratacao(dataContratacao);
        contrato.setJustificativaNorma1(request.justificativaNorma1());
        preencher(contrato, request);
        contratoRepository.save(contrato);

        if (posteriorACarga) {
            lancamentoService.criar(new LancamentoRequest(dataContratacao, "Contratação " + contrato.getCredor(),
                    contrato.getTitularidade(), "Contratação de dívida", null, List.of(
                    new PartidaRequest(request.contaContrapartidaId(), Natureza.D, request.saldoDevedorInicial()),
                    new PartidaRequest(conta.getId(), Natureza.C, request.saldoDevedorInicial(), contrato.getId()))),
                    OrigemLancamento.AJUSTE_CONTRATO);
        } else {
            aberturaService.sincronizarContratos(contrato.getTitularidade());
        }
        return contrato;
    }

    /**
     * Altera os dados cadastrais; o saldo devedor inicial nunca muda depois de criado e a conta
     * só muda pela reclassificação, que gera o lançamento.
     */
    @Transactional
    public ContratoPassivo editar(Long id, ContratoRequest request) {
        ContratoPassivo contrato = buscar(id);
        if (!contrato.getConta().getId().equals(request.contaId())) {
            throw new RegraContabilException("CONTA_DO_CONTRATO_SO_POR_RECLASSIFICACAO",
                    "Para mudar a conta do contrato use Ajuste/Acordo → Reclassificação");
        }
        Titularidade anterior = contrato.getTitularidade();
        preencher(contrato, request);
        if (anterior != contrato.getTitularidade() && contrato.getSaldoDevedorInicial().signum() != 0) {
            aberturaService.sincronizarContratos(anterior);
            aberturaService.sincronizarContratos(contrato.getTitularidade());
        }
        return contrato;
    }

    @Transactional(readOnly = true)
    public BigDecimal saldoAtual(ContratoPassivo contrato) {
        return contrato.getSaldoDevedorInicial().add(partidaRepository.creditosMenosDebitos(contrato, Natureza.D));
    }

    /** Juros = saldo atual × taxa mensal; amortização = parcela − juros. Pode criar a conta padrão de pagamento. */
    @Transactional
    public PagamentoParcelaRequest sugerirPagamento(Long id, LocalDate data, Long contaPagamentoId) {
        ContratoPassivo contrato = buscar(id);
        BigDecimal juros = jurosDoMes(contrato);
        Long conta = contaPagamentoId != null ? contaPagamentoId : contaPadraoDePagamento(contrato);
        return new PagamentoParcelaRequest(data, conta, juros, contrato.getValorParcela().subtract(juros));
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
        Long contaPagamento = request.contaPagamentoId() != null ? request.contaPagamentoId() : contaPadraoDePagamento(contrato);
        partidas.add(new PartidaRequest(contaPagamento, Natureza.C, amortizacao.add(juros)));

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
                // Sem vínculo ao contrato: a reclassificação muda a conta, não o saldo devedor
                yield List.of(
                        new PartidaRequest(contaContrato, Natureza.D, saldo),
                        new PartidaRequest(destino.getId(), Natureza.C, saldo));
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
        contrato.setTitularidade(request.titularidade());
        contrato.setValorOriginal(request.valorOriginal());
        contrato.setValorParcela(request.valorParcela());
        contrato.setParcelasAVencer(request.parcelasAVencer());
        contrato.setTaxaMensal(request.taxaMensal());
        contrato.setInicioCarencia(request.inicioCarencia());
        contrato.setStatus(request.status());
        contrato.setDescontoEmFolha(request.descontoEmFolha());
    }

    /**
     * Norma 1: empréstimo novo é proibido e compra parcelada só cabe se a parcela couber no teto mensal já aprovado
     * (margem do teto de gastos variáveis no mês da compra). Fora disso, só com justificativa registrada.
     */
    private void exigirRespaldoNorma1(Conta conta, BigDecimal parcela, LocalDate data) {
        if (!conta.getCodigo().startsWith(CARTOES)) {
            throw new RegraContabilException("NORMA_1_SEM_ORCAMENTO",
                    "Norma 1: novo empréstimo é proibido; registre a justificativa para incluí-lo");
        }
        BigDecimal margem = orcamentoService.tetoVariavel(data).mes().disponivel();
        if (parcela == null || parcela.compareTo(margem) > 0) {
            throw new RegraContabilException("NORMA_1_SEM_ORCAMENTO", String.format(java.util.Locale.forLanguageTag("pt-BR"),
                    "Norma 1: a parcela (R$ %,.2f) não cabe na margem do teto variável de %02d/%d (R$ %,.2f); registre a justificativa",
                    parcela == null ? BigDecimal.ZERO : parcela, data.getMonthValue(), data.getYear(), margem));
        }
    }

    private Conta contaDePassivo(Long contaId) {
        Conta conta = contaService.buscar(contaId);
        if (!conta.isDividaContratual() || !conta.isLancavel()) {
            throw new RegraContabilException("CONTA_CONTRATO_INVALIDA",
                    "Contrato precisa de uma conta analítica ativa de passivo exigível (2.1 ou 2.2), não " + conta.getCodigo());
        }
        return conta;
    }

    /** Consignado sai do contracheque (1.1.3.01, conta transitória); o resto, da conta corrente (1.1.1.01). */
    private Long contaPadraoDePagamento(ContratoPassivo contrato) {
        Conta conta = contrato.isDescontoEmFolha()
                ? contaService.obterOuCriar(CONTA_FOLHA, "Folha de Pagamento a Liquidar (Conta Transitória)", ClassificacaoDfc.NAO_SE_APLICA)
                : contaService.obterOuCriar(CONTA_BANCO, "Banco do Brasil — Conta Corrente", ClassificacaoDfc.NAO_SE_APLICA);
        return conta.getId();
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
