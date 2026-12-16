package junior.rafael.financeiro.contrato;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.contrato.TipoAjuste;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.request.AjusteContratoRequest;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PagamentoParcelaRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.AvalancheResponse;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.LancamentoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class ContratoServiceTest {

    static final LocalDate CARGA = LocalDate.of(2027, 1, 1);

    @Autowired
    ContratoService contratoService;
    @Autowired
    ContaService contaService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    AberturaService aberturaService;

    Conta banco;
    Conta emprestimos;
    Conta atrasados;

    @BeforeEach
    void contas() {
        banco = contaService.criar(new ContaRequest("1.1.1.01", "Banco do Brasil — Conta Corrente", ClassificacaoDfc.NAO_SE_APLICA, null, null));
        emprestimos = contaService.criar(new ContaRequest("2.1.1.01", "Empréstimos e Consignados Vigentes Curto Prazo", ClassificacaoDfc.FINANCIAMENTO, null, null));
        atrasados = contaService.criar(new ContaRequest("2.1.3.01", "Passivos em Atraso / Negociação", ClassificacaoDfc.FINANCIAMENTO, null, null));
    }

    @Test
    void saldoAtualEhInicialMaisCreditosMenosDebitosVinculados() {
        ContratoPassivo contrato = contratoService.criar(contrato("Crédito Salário BB", emprestimos, "10000.00", "1000.00", "6.81", StatusContrato.ATIVO, CARGA, null));

        lancar(emprestimos, banco, "300.00", contrato, Natureza.D);   // amortização: reduz
        lancar(banco, emprestimos, "50.00", contrato, Natureza.C);    // novo crédito vinculado: aumenta
        lancar(emprestimos, banco, "999.00", null, Natureza.D);       // sem vínculo: não afeta o contrato

        assertThat(contratoService.saldoAtual(contrato)).isEqualByComparingTo("9750.00");
    }

    @Test
    void pagarParcelaSeparaJurosEAmortizacao() {
        ContratoPassivo contrato = contratoService.criar(contrato("Crédito Salário BB", emprestimos, "10000.00", "1000.00", "6.81", StatusContrato.ATIVO, CARGA, null));

        Lancamento pagamento = contratoService.pagarParcela(contrato.getId(),
                new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10), banco.getId(), null, null));

        assertThat(valor(pagamento, "2.1.1.01", Natureza.D)).isEqualByComparingTo("319.00");
        assertThat(valor(pagamento, "3.6.2.01", Natureza.D)).isEqualByComparingTo("681.00");
        assertThat(valor(pagamento, "1.1.1.01", Natureza.C)).isEqualByComparingTo("1000.00");
        assertThat(contratoService.saldoAtual(contrato)).isEqualByComparingTo("9681.00");
        assertThat(contrato.getParcelasAVencer()).isEqualTo(11);
    }

    @Test
    void pagarParcelaAceitaJurosEAmortizacaoInformados() {
        ContratoPassivo contrato = contratoService.criar(contrato("Crédito Salário BB", emprestimos, "10000.00", "1000.00", "6.81", StatusContrato.ATIVO, CARGA, null));

        Lancamento pagamento = contratoService.pagarParcela(contrato.getId(),
                new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10), banco.getId(), new BigDecimal("680.12"), new BigDecimal("322.40")));

        assertThat(valor(pagamento, "3.6.2.01", Natureza.D)).isEqualByComparingTo("680.12");
        assertThat(valor(pagamento, "1.1.1.01", Natureza.C)).isEqualByComparingTo("1002.52");
        assertThat(contratoService.saldoAtual(contrato)).isEqualByComparingTo("9677.60");
    }

    @Test
    void parcelaDeConsignadoEmFolhaCreditaAFolhaDePagamentoALiquidar() {
        ContratoPassivo consignado = contratoService.criar(emFolha(contrato("Consignado BB", emprestimos, "10000.00", "500.00", "1.64", StatusContrato.ATIVO, CARGA, null)));

        Lancamento pagamento = contratoService.pagarParcela(consignado.getId(),
                new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10), null, null, null));

        assertThat(valor(pagamento, "1.1.3.01", Natureza.C)).isEqualByComparingTo("500.00");
        assertThat(valor(pagamento, "1.1.1.01", Natureza.C)).isEqualByComparingTo("0");
    }

    @Test
    void parcelaSemContaInformadaSaiDoBancoDoBrasil() {
        ContratoPassivo contrato = contratoService.criar(contrato("Crédito Salário BB", emprestimos, "10000.00", "1000.00", "6.81", StatusContrato.ATIVO, CARGA, null));

        Lancamento pagamento = contratoService.pagarParcela(contrato.getId(),
                new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10), null, null, null));

        assertThat(valor(pagamento, "1.1.1.01", Natureza.C)).isEqualByComparingTo("1000.00");
    }

    @Test
    void avalancheOrdenaAtivosPorTaxaESeparaAtrasados() {
        contratoService.criar(contrato("Consignado", emprestimos, "5000.00", "300.00", "1.80", StatusContrato.ATIVO, CARGA, null));
        contratoService.criar(contrato("Crédito Salário BB", emprestimos, "8000.00", "700.00", "6.81", StatusContrato.ATIVO, CARGA, null));
        ContratoRequest reneg = contrato("Renegociação BB 99310209", emprestimos, "40000.00", "1390.90", "2.10", StatusContrato.CARENCIA_FUTURA, CARGA, null);
        contratoService.criar(withCarencia(reneg, LocalDate.of(2027, 5, 1)));
        contratoService.criar(contrato("Cooperforte", atrasados, "42916.87", "0", "0", StatusContrato.ATRASADO_ACORDO, CARGA, null));

        AvalancheResponse abril = contratoService.avalanche(LocalDate.of(2027, 4, 30));
        assertThat(abril.ativos()).extracting("credor").containsExactly("Crédito Salário BB", "Consignado");
        assertThat(abril.carenciaFutura()).extracting("credor").containsExactly("Renegociação BB 99310209");
        assertThat(abril.emAtraso()).extracting("credor").containsExactly("Cooperforte");

        AvalancheResponse maio = contratoService.avalanche(LocalDate.of(2027, 5, 1));
        assertThat(maio.ativos()).extracting("credor").containsExactly("Crédito Salário BB", "Renegociação BB 99310209", "Consignado");
        assertThat(maio.ativos().get(0).saldoAtual()).isEqualByComparingTo("8000.00");
    }

    @Test
    void desagioEmAcordoReduzOSaldoContraDescontosObtidos() {
        ContratoPassivo coop = contratoService.criar(contrato("Cooperforte", atrasados, "42916.87", "0", "0", StatusContrato.ATRASADO_ACORDO, CARGA, null));

        Lancamento ajuste = contratoService.ajustar(coop.getId(),
                new AjusteContratoRequest(TipoAjuste.DESAGIO, LocalDate.of(2027, 2, 1), new BigDecimal("12916.87"), null, "Acordo à vista com 30% de deságio"));

        assertThat(valor(ajuste, "2.1.3.01", Natureza.D)).isEqualByComparingTo("12916.87");
        assertThat(valor(ajuste, "4.3.2.01", Natureza.C)).isEqualByComparingTo("12916.87");
        assertThat(contratoService.saldoAtual(coop)).isEqualByComparingTo("30000.00");
    }

    @Test
    void jurosIncorporadosAumentamOSaldo() {
        ContratoPassivo coop = contratoService.criar(contrato("Cooperforte", atrasados, "42916.87", "0", "0", StatusContrato.ATRASADO_ACORDO, CARGA, null));

        contratoService.ajustar(coop.getId(),
                new AjusteContratoRequest(TipoAjuste.JUROS_INCORPORADOS, LocalDate.of(2027, 2, 1), new BigDecimal("83.13"), null, "Atualização pelo extrato"));

        assertThat(contratoService.saldoAtual(coop)).isEqualByComparingTo("43000.00");
    }

    @Test
    void reclassificacaoMoveOSaldoParaOutraContaSemAlterarOValor() {
        ContratoPassivo coop = contratoService.criar(contrato("Cooperforte", atrasados, "30000.00", "0", "0", StatusContrato.ATRASADO_ACORDO, CARGA, null));

        contratoService.ajustar(coop.getId(),
                new AjusteContratoRequest(TipoAjuste.RECLASSIFICACAO, LocalDate.of(2027, 2, 1), null, emprestimos.getId(), "Acordo parcelado"));

        assertThat(coop.getConta().getCodigo()).isEqualTo("2.1.1.01");
        assertThat(contratoService.saldoAtual(coop)).isEqualByComparingTo("30000.00");
        assertThat(contaService.saldo("2.1.3.01", LocalDate.of(2027, 12, 31))).isEqualByComparingTo("0.00");
        assertThat(contaService.saldo("2.1.1.01", LocalDate.of(2027, 12, 31))).isEqualByComparingTo("30000.00");
    }

    @Test
    void editarNaoAlteraOSaldoDevedorInicial() {
        ContratoPassivo contrato = contratoService.criar(contrato("Crédito Salário BB", emprestimos, "10000.00", "1000.00", "6.81", StatusContrato.ATIVO, CARGA, null));

        contratoService.editar(contrato.getId(), contrato("Crédito Salário BB", emprestimos, "1.00", "900.00", "5.00", StatusContrato.ATIVO, CARGA, null));

        assertThat(contrato.getSaldoDevedorInicial()).isEqualByComparingTo("10000.00");
        assertThat(contrato.getValorParcela()).isEqualByComparingTo("900.00");
        assertThat(contrato.getTaxaMensal()).isEqualByComparingTo("5.00");
    }

    @Test
    void norma1ExigeJustificativaParaContratoPosteriorACarga() {
        var novo = contrato("Empréstimo novo", emprestimos, "2000.00", "200.00", "4.00", StatusContrato.ATIVO, LocalDate.of(2027, 3, 1), null);

        assertThatThrownBy(() -> contratoService.criar(novo))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("NORMA_1_SEM_ORCAMENTO");

        ContratoPassivo justificado = contratoService.criar(comContrapartida(
                contrato("Empréstimo novo", emprestimos, "2000.00", "200.00", "4.00", StatusContrato.ATIVO, LocalDate.of(2027, 3, 1), "Emergência médica"), banco));
        assertThat(justificado.getJustificativaNorma1()).isEqualTo("Emergência médica");
    }

    @Test
    void contratoPrecisaDeContaAnaliticaDePassivo() {
        assertThatThrownBy(() -> contratoService.criar(contrato("X", banco, "10.00", "1.00", "1.00", StatusContrato.ATIVO, CARGA, null)))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTA_CONTRATO_INVALIDA");
    }

    @Test
    void contratoDaCargaEntraNaAberturaDoTitularEOSaldoBateComOBalanco() {
        ContratoPassivo contrato = contratoService.criar(contrato("Crédito Salário BB", emprestimos, "10000.00", "1000.00", "6.81", StatusContrato.ATIVO, CARGA, null));

        Lancamento abertura = aberturaService.abertura(Titularidade.RAFAEL).orElseThrow();
        assertThat(valor(abertura, "2.1.1.01", Natureza.C)).isEqualByComparingTo("10000.00");
        assertThat(abertura.totalDebitos()).isEqualByComparingTo(abertura.totalCreditos());
        assertThat(contaService.saldo("2.1.1.01", CARGA)).isEqualByComparingTo(contratoService.saldoAtual(contrato));

        contratoService.pagarParcela(contrato.getId(), new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10), banco.getId(), null, null));
        assertThat(contaService.saldo("2.1.1.01", LocalDate.of(2027, 1, 31))).isEqualByComparingTo(contratoService.saldoAtual(contrato));
    }

    @Test
    void saldoInicialDeContaDePassivoExigivelVemSoDosContratos() {
        contratoService.criar(contrato("Crédito Salário BB", emprestimos, "10000.00", "1000.00", "6.81", StatusContrato.ATIVO, CARGA, null));

        assertThatThrownBy(() -> aberturaService.definirSaldoInicial(emprestimos.getId(), Titularidade.RAFAEL, new BigDecimal("1.00")))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("SALDO_DE_PASSIVO_VEM_DOS_CONTRATOS");
    }

    @Test
    void regravarAAberturaDepoisDeReclassificarMantemOSaldoNaContaDeOrigem() {
        ContratoPassivo coop = contratoService.criar(contrato("Cooperforte", atrasados, "30000.00", "0", "0", StatusContrato.ATRASADO_ACORDO, CARGA, null));
        contratoService.ajustar(coop.getId(),
                new AjusteContratoRequest(TipoAjuste.RECLASSIFICACAO, LocalDate.of(2027, 2, 1), null, emprestimos.getId(), "Acordo parcelado"));

        aberturaService.definirSaldoInicial(banco.getId(), Titularidade.RAFAEL, new BigDecimal("500.00"));

        assertThat(contaService.saldo("2.1.3.01", LocalDate.of(2027, 12, 31))).isEqualByComparingTo("0.00");
        assertThat(contaService.saldo("2.1.1.01", LocalDate.of(2027, 12, 31))).isEqualByComparingTo("30000.00");
    }

    @Test
    void trocarTitularidadeDoContratoMoveOSaldoParaAAberturaDoNovoTitular() {
        ContratoPassivo contrato = contratoService.criar(contrato("Consignado", emprestimos, "5000.00", "300.00", "1.80", StatusContrato.ATIVO, CARGA, null));

        contratoService.editar(contrato.getId(), comTitular(contrato("Consignado", emprestimos, "5000.00", "300.00", "1.80", StatusContrato.ATIVO, CARGA, null), Titularidade.MARISA));

        assertThat(aberturaService.abertura(Titularidade.RAFAEL)).isEmpty();
        assertThat(valor(aberturaService.abertura(Titularidade.MARISA).orElseThrow(), "2.1.1.01", Natureza.C)).isEqualByComparingTo("5000.00");
    }

    @Test
    void editarNaoTrocaAContaDoContrato() {
        ContratoPassivo contrato = contratoService.criar(contrato("Cooperforte", atrasados, "30000.00", "0", "0", StatusContrato.ATRASADO_ACORDO, CARGA, null));

        assertThatThrownBy(() -> contratoService.editar(contrato.getId(), contrato("Cooperforte", emprestimos, "30000.00", "0", "0", StatusContrato.ATRASADO_ACORDO, CARGA, null)))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTA_DO_CONTRATO_SO_POR_RECLASSIFICACAO");
    }

    @Test
    void contratoNovoDepoisDaCargaNasceDeUmLancamentoEPodeNaoTerSaldoDigitado() {
        ContratoPassivo novo = contratoService.criar(comContrapartida(
                contrato("Empréstimo novo", emprestimos, "2000.00", "200.00", "4.00", StatusContrato.ATIVO, LocalDate.of(2027, 3, 1), "Emergência médica"), banco));

        assertThat(novo.getSaldoDevedorInicial()).isEqualByComparingTo("0.00");
        assertThat(contratoService.saldoAtual(novo)).isEqualByComparingTo("2000.00");
        assertThat(contaService.saldo("2.1.1.01", LocalDate.of(2027, 3, 31))).isEqualByComparingTo("2000.00");
        assertThat(contaService.saldo("1.1.1.01", LocalDate.of(2027, 3, 31))).isEqualByComparingTo("2000.00");
        assertThat(aberturaService.abertura(Titularidade.RAFAEL)).isEmpty();
    }

    @Test
    void contratoNovoDepoisDaCargaExigeContaDeContrapartida() {
        var semContrapartida = contrato("Empréstimo novo", emprestimos, "2000.00", "200.00", "4.00", StatusContrato.ATIVO, LocalDate.of(2027, 3, 1), "Emergência médica");

        assertThatThrownBy(() -> contratoService.criar(semContrapartida))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTRAPARTIDA_OBRIGATORIA");
    }

    @Test
    void dataDeContratacaoEhObrigatoria() {
        var semData = contrato("Empréstimo novo", emprestimos, "2000.00", "200.00", "4.00", StatusContrato.ATIVO, null, null);

        assertThatThrownBy(() -> contratoService.criar(semData))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CAMPO_OBRIGATORIO");
    }

    @Test
    void partidaVinculadaAoContratoPrecisaEstarNaContaDele() {
        ContratoPassivo contrato = contratoService.criar(contrato("Crédito Salário BB", emprestimos, "10000.00", "1000.00", "6.81", StatusContrato.ATIVO, CARGA, null));

        assertThatThrownBy(() -> lancar(atrasados, banco, "100.00", contrato, Natureza.D))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTRATO_EM_CONTA_INVALIDA");
    }

    private void lancar(Conta debito, Conta credito, String valor, ContratoPassivo contrato, Natureza ladoDoContrato) {
        Long contratoId = contrato == null ? null : contrato.getId();
        lancamentoService.criar(new LancamentoRequest(LocalDate.of(2027, 1, 5), "teste", Titularidade.RAFAEL, null, null, List.of(
                new PartidaRequest(debito.getId(), Natureza.D, new BigDecimal(valor), ladoDoContrato == Natureza.D ? contratoId : null),
                new PartidaRequest(credito.getId(), Natureza.C, new BigDecimal(valor), ladoDoContrato == Natureza.C ? contratoId : null))));
    }

    private static BigDecimal valor(Lancamento lancamento, String codigo, Natureza natureza) {
        return lancamento.getPartidas().stream()
                .filter(p -> p.getConta().getCodigo().equals(codigo) && p.getNatureza() == natureza)
                .map(Partida::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static ContratoRequest contrato(String credor, Conta conta, String saldo, String parcela, String taxa,
                                            StatusContrato status, LocalDate dataContratacao, String justificativa) {
        return new ContratoRequest(credor, "CTR-" + credor.hashCode(), conta.getId(), Titularidade.RAFAEL,
                new BigDecimal(saldo), new BigDecimal(saldo), new BigDecimal(parcela), 12, new BigDecimal(taxa),
                null, status, dataContratacao, justificativa, null, false);
    }

    private static ContratoRequest comContrapartida(ContratoRequest r, Conta contrapartida) {
        return new ContratoRequest(r.credor(), r.numeroContrato(), r.contaId(), r.titularidade(), r.valorOriginal(),
                r.saldoDevedorInicial(), r.valorParcela(), r.parcelasAVencer(), r.taxaMensal(), r.inicioCarencia(), r.status(),
                r.dataContratacao(), r.justificativaNorma1(), contrapartida.getId(), r.descontoEmFolha());
    }

    private static ContratoRequest emFolha(ContratoRequest r) {
        return new ContratoRequest(r.credor(), r.numeroContrato(), r.contaId(), r.titularidade(), r.valorOriginal(),
                r.saldoDevedorInicial(), r.valorParcela(), r.parcelasAVencer(), r.taxaMensal(), r.inicioCarencia(), r.status(),
                r.dataContratacao(), r.justificativaNorma1(), r.contaContrapartidaId(), true);
    }

    private static ContratoRequest comTitular(ContratoRequest r, Titularidade titular) {
        return new ContratoRequest(r.credor(), r.numeroContrato(), r.contaId(), titular, r.valorOriginal(),
                r.saldoDevedorInicial(), r.valorParcela(), r.parcelasAVencer(), r.taxaMensal(), r.inicioCarencia(), r.status(),
                r.dataContratacao(), r.justificativaNorma1(), r.contaContrapartidaId(), r.descontoEmFolha());
    }

    private static ContratoRequest withCarencia(ContratoRequest r, LocalDate inicio) {
        return new ContratoRequest(r.credor(), r.numeroContrato(), r.contaId(), r.titularidade(), r.valorOriginal(),
                r.saldoDevedorInicial(), r.valorParcela(), r.parcelasAVencer(), r.taxaMensal(), inicio, r.status(),
                r.dataContratacao(), r.justificativaNorma1(), r.contaContrapartidaId(), r.descontoEmFolha());
    }
}
