package junior.rafael.financeiro.relatorio;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.EstornoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PagamentoParcelaRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.DfcResponse;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.DemonstracaoFluxosCaixaService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Janeiro/2027 fictício de Rafael, com as contas classificadas como no Anexo I: folha pela transitória, consignado em
 * folha, CDC pago no banco com amortização extra, Avalanche, pensão, IOF, fatura do cartão, aporte de reserva e um
 * aporte lançado contra o PL.
 */
@IntegrationTest
@AutoConfigureMockMvc
class DfcTest {

    static final LocalDate JAN = LocalDate.of(2027, 1, 5);
    static final LocalDate FEV = LocalDate.of(2027, 2, 3);

    @Autowired
    DemonstracaoFluxosCaixaService dfcService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContaService contaService;
    @Autowired
    ContratoService contratoService;
    @Autowired
    AberturaService aberturaService;
    @Autowired
    MockMvc mvc;

    Conta banco, folha, previdencia, emprestimos, cartao, pl, pensao, plano, juros, salario, salarioMarisa, extras;
    ContratoPassivo consignado, cdc;
    Lancamento pagamentoCdc;

    @BeforeEach
    void janeiro() {
        banco = conta("1.1.1.01", "Banco do Brasil", ClassificacaoDfc.NAO_SE_APLICA, Titularidade.COMUM);
        folha = conta("1.1.3.01", "Folha a Liquidar", ClassificacaoDfc.NAO_SE_APLICA, Titularidade.COMUM);
        previdencia = conta("1.2.2.01", "Previdência Privada", ClassificacaoDfc.INVESTIMENTO, Titularidade.RAFAEL);
        emprestimos = conta("2.1.1.01", "Empréstimos", ClassificacaoDfc.FINANCIAMENTO, Titularidade.RAFAEL);
        cartao = conta("2.1.2.01", "Cartão Ourocard", ClassificacaoDfc.OPERACIONAL, Titularidade.COMUM);
        pl = conta("2.3.1.01", "Patrimônio Líquido / Balanço de Abertura", ClassificacaoDfc.NAO_SE_APLICA, Titularidade.COMUM);
        pensao = conta("3.2.1.01", "Pensões Fixas Obrigatórias", ClassificacaoDfc.OPERACIONAL, Titularidade.RAFAEL);
        plano = conta("3.3.1.01", "Plano de Saúde Familiar", ClassificacaoDfc.OPERACIONAL, Titularidade.COMUM);
        juros = conta("3.6.2.01", "Juros, Encargos Financeiros e IOF", ClassificacaoDfc.OPERACIONAL, Titularidade.COMUM);
        salario = conta("4.1.1.01", "Salários — Rafael", ClassificacaoDfc.OPERACIONAL, Titularidade.RAFAEL);
        salarioMarisa = conta("4.1.1.02", "Salários — Marisa", ClassificacaoDfc.OPERACIONAL, Titularidade.MARISA);
        extras = conta("4.2.1.01", "Rendas Extras", ClassificacaoDfc.OPERACIONAL, Titularidade.RAFAEL);

        aberturaService.definirSaldoInicial(banco.getId(), Titularidade.RAFAEL, new BigDecimal("1000.00"));
        consignado = contrato("Consignado", "150.00", true);
        cdc = contrato("CDC", "300.00", false);

        // Folha: bruto na receita; plano, previdência e consignado saem da transitória; o líquido vai ao banco
        lancar(JAN, Titularidade.RAFAEL, p(folha, Natureza.D, "9000.00"), p(salario, Natureza.C, "9000.00"));
        lancar(JAN, Titularidade.RAFAEL, p(previdencia, Natureza.D, "362.90"), p(plano, Natureza.D, "794.04"),
                p(folha, Natureza.C, "1156.94"));
        contratoService.pagarParcela(consignado.getId(), new PagamentoParcelaRequest(JAN, folha.getId(),
                new BigDecimal("75.00"), new BigDecimal("75.00")));
        lancar(JAN, Titularidade.RAFAEL, p(banco, Natureza.D, "7693.06"), p(folha, Natureza.C, "7693.06"));

        // CDC no banco: 350 pagos (100 de juros) contra parcela de 300, e mais 1.000 de Avalanche
        pagamentoCdc = contratoService.pagarParcela(cdc.getId(), new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10),
                banco.getId(), new BigDecimal("100.00"), new BigDecimal("250.00")));
        lancar(LocalDate.of(2027, 1, 20), Titularidade.RAFAEL,
                new PartidaRequest(emprestimos.getId(), Natureza.D, new BigDecimal("1000.00"), cdc.getId()),
                p(banco, Natureza.C, "1000.00"));

        lancar(LocalDate.of(2027, 1, 8), Titularidade.RAFAEL, p(pensao, Natureza.D, "366.24"), p(banco, Natureza.C, "366.24"));
        lancar(LocalDate.of(2027, 1, 12), Titularidade.RAFAEL, p(juros, Natureza.D, "12.50"), p(banco, Natureza.C, "12.50"));
        lancar(LocalDate.of(2027, 1, 14), Titularidade.RAFAEL, p(cartao, Natureza.D, "200.00"), p(banco, Natureza.C, "200.00"));
        lancar(LocalDate.of(2027, 1, 16), Titularidade.RAFAEL, p(previdencia, Natureza.D, "100.00"), p(banco, Natureza.C, "100.00"));
        lancar(LocalDate.of(2027, 1, 18), Titularidade.RAFAEL, p(banco, Natureza.D, "50.00"), p(pl, Natureza.C, "50.00"));
    }

    @Test
    void dfcDoMesSeparaJurosDaParcelaEConcilia() {
        DfcResponse d = dfcService.dfc(Periodicidade.MES, 2027, 1, Titularidade.RAFAEL);

        assertLinha(d.operacionais(), "1.1", "7693.06"); // líquido da folha pela transitória
        assertLinha(d.operacionais(), "2.1", "366.24");
        assertLinha(d.operacionais(), "2.2", "200.00"); // fatura do cartão; o plano saiu da folha
        assertLinha(d.operacionais(), "2.3", "112.50"); // 100 de juros da parcela + 12,50 de IOF
        assertLinha(d.operacionais(), "A", "7014.32");
        assertLinha(d.investimento(), "4.1", "100.00");
        assertLinha(d.investimento(), "B", "-100.00");
        assertLinha(d.financiamento(), "6.1", "200.00"); // parcela 300 − juros 100; consignado em folha fora
        assertLinha(d.financiamento(), "6.2", "1050.00"); // 50 acima da parcela + 1.000 de Avalanche
        assertLinha(d.financiamento(), "C", "-1250.00");
        assertLinha(d.outros(), "O", "50.00");
        assertLinha(d.conciliacao(), "SI", "1000.00");
        assertLinha(d.conciliacao(), "VAR", "5714.32");
        assertLinha(d.conciliacao(), "SF", "6714.32");
        assertLinha(d.conciliacao(), "SFBF", "6714.32");
        assertLinha(d.conciliacao(), "DIF", "0");
        assertThat(d.conciliado()).isTrue();
        assertThat(d.indicadores().geracaoOperacional()).isEqualByComparingTo("7014.32");
        assertThat(d.indicadores().margemOperacional()).isEqualByComparingTo("0.9118");
        assertThat(d.indicadores().coberturaDivida()).isEqualByComparingTo("5.6115");
    }

    @Test
    void estornoDoPagamentoDeParcelaSaiDosJurosEDaAmortizacao() {
        lancamentoService.estornar(pagamentoCdc.getId(), new EstornoRequest(LocalDate.of(2027, 1, 11), "Pago em duplicidade"));

        DfcResponse d = dfcService.dfc(Periodicidade.MES, 2027, 1, Titularidade.RAFAEL);

        assertLinha(d.operacionais(), "2.3", "12.50");
        assertLinha(d.financiamento(), "6.1", "0");
        assertLinha(d.financiamento(), "6.2", "1000.00");
        assertThat(d.conciliado()).isTrue();
    }

    @Test
    void estornoDeParcelaEmOutroMesSaiDosJurosEDaAmortizacao() {
        lancamentoService.estornar(pagamentoCdc.getId(), new EstornoRequest(FEV, "Pago em duplicidade"));

        DfcResponse d = dfcService.dfc(Periodicidade.MES, 2027, 2, Titularidade.RAFAEL);

        assertLinha(d.operacionais(), "2.3", "-100.00");
        assertLinha(d.financiamento(), "6.1", "-200.00");
        assertLinha(d.financiamento(), "6.2", "-50.00");
        assertThat(d.conciliado()).isTrue();
    }

    @Test
    void parcelaDeCartaoVaiParaDespesaOperacional() {
        ContratoPassivo compra = contratoService.criar(new ContratoRequest("Compra parcelada", null, cartao.getId(),
                Titularidade.RAFAEL, null, new BigDecimal("1200.00"), new BigDecimal("200.00"), 6, BigDecimal.ZERO,
                JAN.withDayOfMonth(1), StatusContrato.ATIVO, JAN.withDayOfMonth(1), null, null, false));
        contratoService.pagarParcela(compra.getId(), new PagamentoParcelaRequest(FEV, banco.getId(), BigDecimal.ZERO,
                new BigDecimal("200.00")));

        DfcResponse d = dfcService.dfc(Periodicidade.MES, 2027, 2, Titularidade.RAFAEL);

        assertLinha(d.operacionais(), "2.2", "200.00");
        assertLinha(d.financiamento(), "6.1", "0");
        assertLinha(d.financiamento(), "6.2", "0");
        assertThat(d.conciliado()).isTrue();
    }

    @Test
    void estornoDeParcelaDeCartaoEmOutroMesSaiDaDespesaOperacional() {
        ContratoPassivo compra = contratoService.criar(new ContratoRequest("Compra parcelada", null, cartao.getId(),
                Titularidade.RAFAEL, null, new BigDecimal("1200.00"), new BigDecimal("200.00"), 6, BigDecimal.ZERO,
                JAN.withDayOfMonth(1), StatusContrato.ATIVO, JAN.withDayOfMonth(1), null, null, false));
        Lancamento pagamento = contratoService.pagarParcela(compra.getId(), new PagamentoParcelaRequest(FEV, banco.getId(),
                BigDecimal.ZERO, new BigDecimal("200.00")));
        lancamentoService.estornar(pagamento.getId(), new EstornoRequest(LocalDate.of(2027, 3, 2), "Cobrança indevida"));

        DfcResponse d = dfcService.dfc(Periodicidade.MES, 2027, 3, Titularidade.RAFAEL);

        assertLinha(d.operacionais(), "2.2", "-200.00");
        assertLinha(d.financiamento(), "6.1", "0");
        assertThat(d.conciliado()).isTrue();
    }

    @Test
    void jurosMaioresQueAParcelaMandamAmortizacaoParaExtraordinaria() {
        contratoService.pagarParcela(cdc.getId(), new PagamentoParcelaRequest(FEV, banco.getId(),
                new BigDecimal("350.00"), new BigDecimal("10.00")));

        DfcResponse d = dfcService.dfc(Periodicidade.MES, 2027, 2, Titularidade.RAFAEL);

        assertLinha(d.operacionais(), "2.3", "350.00");
        assertLinha(d.financiamento(), "6.1", "0");
        assertLinha(d.financiamento(), "6.2", "10.00");
        assertThat(d.conciliado()).isTrue();
    }

    @Test
    void lancamentoCompostoRateiaEntreAtividadesEMostraOPeriodoAnterior() {
        lancar(FEV, Titularidade.RAFAEL, p(banco, Natureza.D, "100.00"),
                p(extras, Natureza.C, "66.67"), p(pl, Natureza.C, "33.33"));

        DfcResponse d = dfcService.dfc(Periodicidade.MES, 2027, 2, Titularidade.RAFAEL);

        assertLinha(d.operacionais(), "1.3", "66.67");
        assertLinha(d.outros(), "O", "33.33");
        DfcResponse.LinhaDfc remuneracao = linha(d.operacionais(), "1.1");
        assertThat(remuneracao.atual()).isEqualByComparingTo("0");
        assertThat(remuneracao.anterior()).isEqualByComparingTo("7693.06");
        assertLinha(d.conciliacao(), "SI", "6714.32");
        assertThat(d.conciliado()).isTrue();
    }

    @Test
    void devolucaoCreditadaEmDespesaReduzODesembolsoEEstornoDeSalarioReduzOIngresso() {
        lancar(FEV, Titularidade.RAFAEL, p(banco, Natureza.D, "50.00"), p(plano, Natureza.C, "50.00"));
        lancar(FEV, Titularidade.RAFAEL, p(salario, Natureza.D, "30.00"), p(banco, Natureza.C, "30.00"));

        DfcResponse d = dfcService.dfc(Periodicidade.MES, 2027, 2, Titularidade.RAFAEL);

        assertLinha(d.operacionais(), "2.2", "-50.00");
        assertLinha(d.operacionais(), "1.3", "0");
        assertLinha(d.operacionais(), "1.1", "-30.00");
        assertThat(d.conciliado()).isTrue();
    }

    @Test
    void consolidadoSomaOsTitularesEConciliaEmCadaFiltro() {
        lancar(LocalDate.of(2027, 1, 6), Titularidade.MARISA, p(banco, Natureza.D, "2600.00"),
                p(salarioMarisa, Natureza.C, "2600.00"));

        for (Titularidade t : Arrays.asList(Titularidade.RAFAEL, Titularidade.MARISA, Titularidade.COMUM, null)) {
            assertThat(dfcService.dfc(Periodicidade.MES, 2027, 1, t).conciliado()).as(String.valueOf(t)).isTrue();
        }
        assertLinha(dfcService.dfc(Periodicidade.MES, 2027, 1, null).operacionais(), "1.1", "10293.06");
        assertLinha(dfcService.dfc(Periodicidade.MES, 2027, 1, Titularidade.MARISA).operacionais(), "1.1", "2600.00");
    }

    @Test
    void endpointDaDfc() throws Exception {
        mvc.perform(get("/api/v1/relatorios/dfc").param("periodicidade", "ANO").param("ano", "2027"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.conciliado").value(true))
                .andExpect(jsonPath("$.operacionais[0].referencia").value("1"))
                .andExpect(jsonPath("$.operacionais[0].codigoConta").value(""))
                .andExpect(jsonPath("$.operacionais[3].codigoConta").value("4.2"))
                .andExpect(jsonPath("$.financiamento[3].codigoConta").value("2.1 / 2.2"))
                .andExpect(jsonPath("$.conciliacao[0].codigoConta").value(""));
        mvc.perform(get("/api/v1/relatorios/dfc").param("periodicidade", "MES").param("ano", "2027"))
                .andExpect(status().isUnprocessableEntity());
    }

    private static void assertLinha(List<DfcResponse.LinhaDfc> linhas, String ref, String atual) {
        assertThat(linha(linhas, ref).atual()).as(ref).isEqualByComparingTo(atual);
    }

    private static DfcResponse.LinhaDfc linha(List<DfcResponse.LinhaDfc> linhas, String ref) {
        return linhas.stream().filter(l -> l.referencia().equals(ref)).findFirst().orElseThrow();
    }

    private ContratoPassivo contrato(String credor, String parcela, boolean emFolha) {
        return contratoService.criar(new ContratoRequest(credor, null, emprestimos.getId(), Titularidade.RAFAEL, null,
                new BigDecimal("5000.00"), new BigDecimal(parcela), 24, new BigDecimal("1.50"), JAN.withDayOfMonth(1),
                StatusContrato.ATIVO, JAN.withDayOfMonth(1), null, null, emFolha));
    }

    private Lancamento lancar(LocalDate data, Titularidade titular, PartidaRequest... partidas) {
        return lancamentoService.criar(new LancamentoRequest(data, "Teste", titular, null, null, List.of(partidas)));
    }

    private static PartidaRequest p(Conta conta, Natureza natureza, String valor) {
        return new PartidaRequest(conta.getId(), natureza, new BigDecimal(valor));
    }

    private Conta conta(String codigo, String titulo, ClassificacaoDfc dfc, Titularidade titular) {
        return contaService.criar(new ContaRequest(codigo, titulo, dfc, null, titular));
    }
}
