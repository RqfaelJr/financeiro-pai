package junior.rafael.financeiro.relatorio;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.contrato.TipoAjuste;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.domain.orcamento.ItemOrcamento;
import junior.rafael.financeiro.request.AjusteContratoRequest;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.EstornoRequest;
import junior.rafael.financeiro.request.ItemOrcamentoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PagamentoParcelaRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.BfResponse;
import junior.rafael.financeiro.response.BoResponse;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.BalancoFinanceiroService;
import junior.rafael.financeiro.service.BalancoOrcamentarioService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.OrcamentoService;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * Janeiro/2027 fictício de Rafael: folha bruta pela transitória, consignado em folha, CDC pago no banco com
 * amortização extra, pensão (com um lançamento duplicado estornado), IOF, VA, contrapartida patronal e deságio.
 */
@IntegrationTest
@AutoConfigureMockMvc
class BalancoOrcamentarioFinanceiroTest {

    static final LocalDate JAN = LocalDate.of(2027, 1, 5);

    @Autowired
    BalancoOrcamentarioService boService;
    @Autowired
    BalancoFinanceiroService bfService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContaService contaService;
    @Autowired
    ContratoService contratoService;
    @Autowired
    OrcamentoService orcamentoService;
    @Autowired
    AberturaService aberturaService;
    @Autowired
    MockMvc mvc;

    Conta banco, va, folha, previdencia, emprestimos, atrasados, reservaPatronal, pensao, supermercadoVa, plano,
            juros, salario, salarioMarisa, extras, rendimentos, descontos;
    ContratoPassivo consignado, cdc, cooperforte;

    @BeforeEach
    void janeiro() {
        banco = conta("1.1.1.01", "Banco do Brasil", null, Titularidade.COMUM);
        va = conta("1.1.2.01", "Cartão VA", Regime.BENEFICIO_VA, Titularidade.COMUM);
        folha = conta("1.1.3.01", "Folha a Liquidar", null, Titularidade.COMUM);
        previdencia = conta("1.2.2.01", "Previdência Privada", null, Titularidade.RAFAEL);
        emprestimos = conta("2.1.1.01", "Empréstimos", null, Titularidade.RAFAEL);
        atrasados = conta("2.1.3.01", "Passivos em Atraso", null, Titularidade.RAFAEL);
        reservaPatronal = conta("2.3.3.01", "Reserva Patronal", null, Titularidade.RAFAEL);
        pensao = conta("3.2.1.01", "Pensões Fixas Obrigatórias", null, Titularidade.RAFAEL);
        supermercadoVa = conta("3.2.2.01", "Supermercado — VA", Regime.BENEFICIO_VA, Titularidade.COMUM);
        plano = conta("3.3.1.01", "Plano de Saúde Familiar", null, Titularidade.COMUM);
        juros = conta("3.6.2.01", "Juros, Encargos Financeiros e IOF", null, Titularidade.COMUM);
        salario = conta("4.1.1.01", "Salários — Rafael", null, Titularidade.RAFAEL);
        salarioMarisa = conta("4.1.1.02", "Salários — Marisa", null, Titularidade.MARISA);
        extras = conta("4.2.1.01", "Rendas Extras", null, Titularidade.RAFAEL);
        rendimentos = conta("4.3.1.01", "Rendimentos", null, Titularidade.RAFAEL);
        descontos = conta("4.3.2.01", "Descontos Obtidos em Acordos", null, Titularidade.COMUM);

        aberturaService.definirSaldoInicial(banco.getId(), Titularidade.RAFAEL, new BigDecimal("1000.00"));
        consignado = contrato("Consignado", "150.00", true, StatusContrato.ATIVO);
        cdc = contrato("CDC", "300.00", false, StatusContrato.ATIVO);
        cooperforte = contrato("Cooperforte", "0.00", false, StatusContrato.ATRASADO_ACORDO);

        // Orçamento: dotação inicial; o plano sobe para 850 em janeiro por alteração
        item(salario, "Salário bruto", GrupoOrcamentario.RECEITA_ORDINARIA, Titularidade.RAFAEL, "9000.00");
        item(salarioMarisa, "Salário Marisa", GrupoOrcamentario.RECEITA_ORDINARIA, Titularidade.MARISA, "2600.00");
        item(pensao, "Pensão Ana", GrupoOrcamentario.DESPESA_FIXA_SAUDE, Titularidade.RAFAEL, "366.24");
        ItemOrcamento planoItem = item(plano, "Plano", GrupoOrcamentario.DESPESA_FIXA_SAUDE, Titularidade.COMUM, "794.04");
        item(previdencia, "Aporte próprio", GrupoOrcamentario.APORTE_PREVIDENCIA, Titularidade.RAFAEL, "362.90");
        List<BigDecimal> novos = new ArrayList<>(planoItem.getValores());
        novos.set(0, new BigDecimal("850.00"));
        orcamentoService.editar(planoItem.getId(), new ItemOrcamentoRequest(2027, null, "Plano", null, null, null,
                novos, "Reajuste do plano"));

        // Folha: bruto na receita; plano, previdência e consignado saem da transitória; o líquido vai ao banco
        lancar(JAN, Titularidade.RAFAEL, p(folha, Natureza.D, "9000.00"), p(salario, Natureza.C, "9000.00"));
        lancar(JAN, Titularidade.RAFAEL, p(previdencia, Natureza.D, "362.90"), p(plano, Natureza.D, "794.04"),
                p(folha, Natureza.C, "1156.94"));
        contratoService.pagarParcela(consignado.getId(), new PagamentoParcelaRequest(JAN, folha.getId(),
                new BigDecimal("75.00"), new BigDecimal("75.00")));
        lancar(JAN, Titularidade.RAFAEL, p(banco, Natureza.D, "7693.06"), p(folha, Natureza.C, "7693.06"));

        // CDC no banco: 350 pagos contra parcela de 300 (50 de amortização extra) e mais 1.000 de Avalanche
        contratoService.pagarParcela(cdc.getId(), new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10), banco.getId(),
                new BigDecimal("100.00"), new BigDecimal("250.00")));
        lancar(LocalDate.of(2027, 1, 20), Titularidade.RAFAEL,
                new PartidaRequest(emprestimos.getId(), Natureza.D, new BigDecimal("1000.00"), cdc.getId()),
                p(banco, Natureza.C, "1000.00"));

        lancar(LocalDate.of(2027, 1, 8), Titularidade.RAFAEL, p(pensao, Natureza.D, "366.24"), p(banco, Natureza.C, "366.24"));
        Lancamento duplicado = lancar(LocalDate.of(2027, 1, 9), Titularidade.RAFAEL,
                p(pensao, Natureza.D, "366.24"), p(banco, Natureza.C, "366.24"));
        lancamentoService.estornar(duplicado.getId(), new EstornoRequest(LocalDate.of(2027, 1, 11), "Duplicado"));
        lancar(LocalDate.of(2027, 1, 12), Titularidade.RAFAEL, p(juros, Natureza.D, "12.50"), p(banco, Natureza.C, "12.50"));

        // Fora do BO e do BF: VA, contrapartida patronal e deságio de acordo
        lancar(LocalDate.of(2027, 1, 15), Titularidade.RAFAEL, p(supermercadoVa, Natureza.D, "400.00"), p(va, Natureza.C, "400.00"));
        lancar(LocalDate.of(2027, 1, 31), Titularidade.RAFAEL, p(previdencia, Natureza.D, "1086.02"),
                p(reservaPatronal, Natureza.C, "1086.02"));
        contratoService.ajustar(cooperforte.getId(), new AjusteContratoRequest(TipoAjuste.DESAGIO,
                LocalDate.of(2027, 1, 25), new BigDecimal("500.00"), null, "Acordo"));
    }

    @Test
    void boDoMesConfrontaPrevistoERealizadoComAsDecisoesDoManual() {
        BoResponse bo = boService.bo(Periodicidade.MES, 2027, 1, Titularidade.RAFAEL);

        assertReceita(bo, "1.1", "9000.00", "9000.00", "9000.00");
        assertReceita(bo, "1.2", "0", "0", "0"); // deságio não é receita orçamentária
        assertReceita(bo, "1.3", "0", "0", "0");
        assertDespesa(bo, "3.1", "0", "0", "12.50"); // juros das parcelas ficam na 4.1
        assertDespesa(bo, "3.2", "366.24", "366.24", "366.24"); // o estorno anula o duplicado
        assertDespesa(bo, "3.3", "0", "0", "794.04"); // plano é COMUM no orçamento, mas o lançamento é de Rafael
        assertDespesa(bo, "4.1", "450.00", "450.00", "450.00"); // parcela cheia, até o valor do contrato
        assertDespesa(bo, "4.2", "0", "0", "1050.00"); // 50 acima da parcela + 1.000 de Avalanche
        assertDespesa(bo, "4.3", "362.90", "362.90", "362.90"); // sem a contrapartida patronal

        assertThat(bo.totalReceitas().realizada()).isEqualByComparingTo("9000.00");
        assertThat(bo.totalDespesas().paga()).isEqualByComparingTo("3035.68");
        assertThat(bo.superavit().paga()).isEqualByComparingTo("5964.32");
        assertThat(bo.deficit().realizada()).isEqualByComparingTo("0");
        assertThat(bo.balanceado()).isTrue();
    }

    @Test
    void boConsolidadoTemPlanoComDotacaoInicialEAtualizadaESemOVa() {
        BoResponse bo = boService.bo(Periodicidade.MES, 2027, 1, null);

        assertReceita(bo, "1.1", "11600.00", "11600.00", "9000.00");
        assertDespesa(bo, "3.3", "794.04", "850.00", "794.04"); // supermercado no VA não entra
        BoResponse.LinhaDespesa outras = linha(bo.despesas(), "3.3");
        assertThat(outras.empenhada()).isEqualByComparingTo(outras.paga());
        assertThat(outras.liquidada()).isEqualByComparingTo(outras.paga());
        assertThat(outras.saldo()).isEqualByComparingTo("55.96");
        assertThat(bo.indicadores().execucaoReceita()).isEqualByComparingTo("0.7759");
    }

    @Test
    void boDoAnoSomaOsDozeMesesDaDotacao() {
        BoResponse bo = boService.bo(Periodicidade.ANO, 2027, null, Titularidade.RAFAEL);

        assertReceita(bo, "1.1", "108000.00", "108000.00", "9000.00");
        assertThat(bo.totalReceitas().saldo()).isEqualByComparingTo("99000.00");
    }

    @Test
    void bfDoMesRateiaOCaixaPelaContrapartidaEFechaEquilibrado() {
        BfResponse bf = bfService.bf(Periodicidade.MES, 2027, 1, Titularidade.RAFAEL);

        assertBf(bf.ingressos(), "1.1.1", "7693.06"); // líquido da folha, via transitória
        assertBf(bf.ingressos(), "4", "1000.00"); // saldo anterior inclui a abertura
        assertBf(bf.dispendios(), "5.1.1", "12.50");
        assertBf(bf.dispendios(), "5.1.2", "366.24");
        assertBf(bf.dispendios(), "5.1.3", "0"); // plano saiu da folha, não do banco
        assertBf(bf.dispendios(), "5.2.1", "300.00"); // consignado em folha não passa pelo caixa
        assertBf(bf.dispendios(), "5.2.2", "1050.00");
        assertBf(bf.dispendios(), "8", "6964.32");

        assertThat(bf.totalIngressos().atual()).isEqualByComparingTo("8693.06");
        assertThat(bf.totalDispendios().atual()).isEqualByComparingTo("8693.06");
        assertThat(bf.equilibrado()).isTrue();
        assertThat(bf.indicadores().variacaoCaixa()).isEqualByComparingTo("5964.32");
    }

    @Test
    void bfRateiaLancamentoCompostoEPeriodoAnteriorEOMesDeAntes() {
        lancar(LocalDate.of(2027, 2, 3), Titularidade.RAFAEL, p(banco, Natureza.D, "100.00"),
                p(extras, Natureza.C, "66.67"), p(rendimentos, Natureza.C, "33.33"));

        BfResponse bf = bfService.bf(Periodicidade.MES, 2027, 2, Titularidade.RAFAEL);

        assertBf(bf.ingressos(), "1.1.3", "66.67");
        assertBf(bf.ingressos(), "1.1.2", "33.33");
        assertBf(bf.ingressos(), "4", "6964.32");
        BfResponse.LinhaBf remuneracao = linhaBf(bf.ingressos(), "1.1.1");
        assertThat(remuneracao.atual()).isEqualByComparingTo("0");
        assertThat(remuneracao.anterior()).isEqualByComparingTo("7693.06");
        assertThat(bf.equilibrado()).isTrue();
    }

    @Test
    void endpointsDoBoEDoBf() throws Exception {
        mvc.perform(get("/api/v1/relatorios/bo").param("periodicidade", "TRIMESTRE").param("ano", "2027")
                        .param("periodo", "1").param("titularidade", "RAFAEL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.balanceado").value(true))
                .andExpect(jsonPath("$.receitas[0].referencia").value("1"))
                .andExpect(jsonPath("$.receitas[0].codigoConta").value(""))
                .andExpect(jsonPath("$.receitas[1].codigoConta").value("4.1"))
                .andExpect(jsonPath("$.despesas[1].codigoConta").value("3.6.2"))
                .andExpect(jsonPath("$.totalReceitas.codigoConta").value(""));
        mvc.perform(get("/api/v1/relatorios/bf").param("periodicidade", "ANO").param("ano", "2027"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.equilibrado").value(true))
                .andExpect(jsonPath("$.ingressos[2].referencia").value("1.1.1"))
                .andExpect(jsonPath("$.ingressos[2].codigoConta").value("4.1 / 1.1.3"))
                .andExpect(jsonPath("$.totalIngressos.codigoConta").value(""));
        mvc.perform(get("/api/v1/relatorios/bo").param("periodicidade", "MES").param("ano", "2027"))
                .andExpect(status().isUnprocessableEntity());
    }

    private static void assertReceita(BoResponse bo, String ref, String inicial, String atualizada, String realizada) {
        BoResponse.LinhaReceita l = linha(bo.receitas(), ref);
        assertThat(l.previsaoInicial()).as(ref + " inicial").isEqualByComparingTo(inicial);
        assertThat(l.previsaoAtualizada()).as(ref + " atualizada").isEqualByComparingTo(atualizada);
        assertThat(l.realizada()).as(ref + " realizada").isEqualByComparingTo(realizada);
    }

    private static void assertDespesa(BoResponse bo, String ref, String inicial, String atualizada, String paga) {
        BoResponse.LinhaDespesa l = linha(bo.despesas(), ref);
        assertThat(l.dotacaoInicial()).as(ref + " inicial").isEqualByComparingTo(inicial);
        assertThat(l.dotacaoAtualizada()).as(ref + " atualizada").isEqualByComparingTo(atualizada);
        assertThat(l.paga()).as(ref + " paga").isEqualByComparingTo(paga);
    }

    private static void assertBf(List<BfResponse.LinhaBf> linhas, String ref, String atual) {
        assertThat(linhaBf(linhas, ref).atual()).as(ref).isEqualByComparingTo(atual);
    }

    private static <T extends BoResponse.Linha> T linha(List<T> linhas, String ref) {
        return linhas.stream().filter(l -> l.referencia().equals(ref)).findFirst().orElseThrow();
    }

    private static BfResponse.LinhaBf linhaBf(List<BfResponse.LinhaBf> linhas, String ref) {
        return linhas.stream().filter(l -> l.referencia().equals(ref)).findFirst().orElseThrow();
    }

    private ItemOrcamento item(Conta conta, String rubrica, GrupoOrcamentario grupo, Titularidade titular, String mensal) {
        return orcamentoService.novoItem(2027, conta, rubrica, null, titular, grupo,
                Collections.nCopies(12, new BigDecimal(mensal)));
    }

    private ContratoPassivo contrato(String credor, String parcela, boolean emFolha, StatusContrato status) {
        Conta conta = status == StatusContrato.ATRASADO_ACORDO ? atrasados : emprestimos;
        return contratoService.criar(new ContratoRequest(credor, null, conta.getId(), Titularidade.RAFAEL, null,
                new BigDecimal("5000.00"), new BigDecimal(parcela), 24, new BigDecimal("1.50"), JAN.withDayOfMonth(1),
                status, JAN.withDayOfMonth(1), null, null, emFolha));
    }

    private Lancamento lancar(LocalDate data, Titularidade titular, PartidaRequest... partidas) {
        return lancamentoService.criar(new LancamentoRequest(data, "Teste", titular, null, null, List.of(partidas)));
    }

    private static PartidaRequest p(Conta conta, Natureza natureza, String valor) {
        return new PartidaRequest(conta.getId(), natureza, new BigDecimal(valor));
    }

    private Conta conta(String codigo, String titulo, Regime regime, Titularidade titular) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.OPERACIONAL, regime, titular));
    }
}
