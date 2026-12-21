package junior.rafael.financeiro.orcamento;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.PremissaProjecaoRepository;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.PremissaProjecaoRequest;
import junior.rafael.financeiro.response.PremissaProjecaoResponse;
import junior.rafael.financeiro.response.ProjecaoTrienalResponse.LinhaProjecao;
import junior.rafael.financeiro.response.ProjecaoTrienalResponse;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.OrcamentoService;
import junior.rafael.financeiro.service.ProjecaoTrienalService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Projeção trienal AFO (Manual 2.1.2 e 5.4): premissas por exercício e projeção 2027–2029. */
@IntegrationTest
@AutoConfigureMockMvc
class ProjecaoTrienalTest {

    @Autowired
    ProjecaoTrienalService projecaoService;
    @Autowired
    PremissaProjecaoRepository premissaRepository;
    @Autowired
    MockMvc mvc;
    @Autowired
    ContaService contaService;
    @Autowired
    ContratoService contratoService;
    @Autowired
    OrcamentoService orcamentoService;
    @Autowired
    ContaRepository contaRepository;

    /**
     * Cenário fictício: salário de Rafael 9.000/mês, pensão 366,24/mês, plano COMUM 794,04/mês; CDC de 18 parcelas de
     * 1.000 desde jan/2027 (termina em jun/2028) e Renegociação BB de 1.390,90 a partir de mai/2027 (ano cheio depois).
     */
    void cenario() {
        Conta salario = conta("4.1.1.01", "Salários — Rafael", Titularidade.RAFAEL);
        Conta pensao = conta("3.2.1.01", "Pensões Fixas Obrigatórias", Titularidade.RAFAEL);
        Conta plano = conta("3.3.1.01", "Plano de Saúde Familiar", Titularidade.COMUM);
        Conta emprestimos = conta("2.1.1.01", "Empréstimos", Titularidade.RAFAEL);
        Conta longoPrazo = conta("2.2.1.01", "Renegociações Longo Prazo", Titularidade.RAFAEL);
        item(salario, "Salário", GrupoOrcamentario.RECEITA_ORDINARIA, Titularidade.RAFAEL, "9000.00");
        item(pensao, "Pensão", GrupoOrcamentario.DESPESA_FIXA_SAUDE, Titularidade.RAFAEL, "366.24");
        item(plano, "Plano", GrupoOrcamentario.DESPESA_FIXA_SAUDE, Titularidade.COMUM, "794.04");
        contrato("CDC", emprestimos, "1000.00", 18, StatusContrato.ATIVO, LocalDate.of(2027, 1, 1));
        contrato("Renegociação BB", longoPrazo, "1390.90", 60, StatusContrato.CARENCIA_FUTURA, LocalDate.of(2027, 5, 1));
        projecaoService.salvarPremissas(2027, premissa("0.045", "0.045", "1000.00"));
    }

    @Test
    void projetaReceitasEDespesasPelasTaxasEParcelasPeloCronograma() {
        cenario();

        ProjecaoTrienalResponse p = projecaoService.projetar(2027, Titularidade.RAFAEL);

        assertThat(p.anos()).containsExactly(2027, 2028, 2029);
        assertLinha(linha(p.receitas(), "Salário"), "108000.00", "112860.00", "117938.70");
        assertThat(linha(p.receitas(), "Salário").acumulado()).isEqualByComparingTo("338798.70");
        assertLinha(linha(p.despesas(), "Pensão"), "4394.88", "4592.65", "4799.32");
        assertThat(p.despesas()).noneMatch(l -> l.rubrica().equals("Plano")); // COMUM fora do filtro RAFAEL
        assertLinha(linha(p.parcelas(), "CDC"), "12000.00", "6000.00", "0");
        assertLinha(linha(p.parcelas(), "Renegociação BB"), "11127.20", "16690.80", "16690.80");
        assertLinha(p.totalParcelas(), "23127.20", "22690.80", "16690.80");
        assertLinha(p.amortizacaoExtra(), "1000.00", "1000.00", "1000.00");
        assertLinha(p.resultado(), "79477.92", "84576.55", "95448.58");
        assertThat(p.comprometimento().valores().get(0)).isEqualByComparingTo("0.2141");
        assertThat(p.diagnostico()).isEqualTo("SUPERÁVIT TRIENAL");
    }

    @Test
    void consolidadoIncluiItensComuns() {
        cenario();

        ProjecaoTrienalResponse p = projecaoService.projetar(2027, null);

        assertLinha(linha(p.despesas(), "Plano"), "9528.48", "9957.26", "10405.34");
    }

    @Test
    void exercicioVazioDaZeroSemErro() {
        ProjecaoTrienalResponse p = projecaoService.projetar(2031, null);

        assertLinha(p.resultado(), "0", "0", "0");
        assertThat(p.comprometimento().valores()).containsOnlyNulls();
        assertThat(p.diagnostico()).isEqualTo("SEM ORÇAMENTO");
    }

    @Test
    void comprometimentoNuloNoJson() throws Exception {
        mvc.perform(get("/api/v1/projecao/trienal").param("exercicio", "2031"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.comprometimento.valores[0]").value(org.hamcrest.Matchers.nullValue()))
                .andExpect(jsonPath("$.comprometimento.acumulado").value(org.hamcrest.Matchers.nullValue()));
    }

    @Test
    void contratoQueComecaDepoisEntraNaOrdemDaConta() {
        cenario();
        Conta emprestimos = contaRepository.findByCodigo("2.1.1.01").orElseThrow();
        contrato("Empréstimo 2028", emprestimos, "500.00", 12, StatusContrato.CARENCIA_FUTURA, LocalDate.of(2028, 3, 1));

        ProjecaoTrienalResponse p = projecaoService.projetar(2027, Titularidade.RAFAEL);

        assertThat(p.parcelas()).extracting(LinhaProjecao::rubrica)
                .containsExactly("CDC", "Empréstimo 2028", "Renegociação BB");
    }

    @Test
    void endpointDaProjecao() throws Exception {
        cenario();
        mvc.perform(get("/api/v1/projecao/trienal").param("exercicio", "2027").param("titularidade", "CONSOLIDADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.anos[2]").value(2029))
                .andExpect(jsonPath("$.diagnostico").value("SUPERÁVIT TRIENAL"));
    }

    @Test
    void premissasSemRegistroUsamOsPadroesDaPlanilha() {
        PremissaProjecaoResponse p = projecaoService.premissas(2027);

        assertThat(p.exercicio()).isEqualTo(2027);
        assertThat(p.taxaReceitas()).isEqualByComparingTo("0.045");
        assertThat(p.taxaDespesas()).isEqualByComparingTo("0.045");
        assertThat(p.amortizacaoExtraAnual()).isEqualByComparingTo("0");
        assertThat(p.gravada()).isFalse();
    }

    @Test
    void salvarPremissasGravaEAtualiza() {
        projecaoService.salvarPremissas(2027, premissa("0.05", "0.04", "1000.00"));
        projecaoService.salvarPremissas(2027, premissa("0.045", "0.045", "1000.00"));

        PremissaProjecaoResponse p = projecaoService.premissas(2027);
        assertThat(p.taxaReceitas()).isEqualByComparingTo("0.045");
        assertThat(p.taxaDespesas()).isEqualByComparingTo("0.045");
        assertThat(p.amortizacaoExtraAnual()).isEqualByComparingTo("1000.00");
        assertThat(p.gravada()).isTrue();
        assertThat(premissaRepository.count()).isEqualTo(1);
    }

    @Test
    void premissaInvalidaDa422() throws Exception {
        mvc.perform(put("/api/v1/projecao/premissas").param("exercicio", "2027").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taxaReceitas\":-1,\"taxaDespesas\":0.045,\"amortizacaoExtraAnual\":0}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(put("/api/v1/projecao/premissas").param("exercicio", "2027").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taxaReceitas\":0.045,\"taxaDespesas\":0.045,\"amortizacaoExtraAnual\":-1}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/projecao/premissas").param("exercicio", "2027"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gravada").value(false));
    }

    private static void assertLinha(LinhaProjecao l, String t, String t1, String t2) {
        assertThat(l.valores().get(0)).as(l.rubrica() + " T").isEqualByComparingTo(t);
        assertThat(l.valores().get(1)).as(l.rubrica() + " T+1").isEqualByComparingTo(t1);
        assertThat(l.valores().get(2)).as(l.rubrica() + " T+2").isEqualByComparingTo(t2);
    }

    private static LinhaProjecao linha(List<LinhaProjecao> linhas, String rubrica) {
        return linhas.stream().filter(l -> l.rubrica().equals(rubrica)).findFirst().orElseThrow();
    }

    private Conta conta(String codigo, String titulo, Titularidade titular) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.OPERACIONAL, null, titular));
    }

    private void item(Conta conta, String rubrica, GrupoOrcamentario grupo, Titularidade titular, String mensal) {
        orcamentoService.novoItem(2027, conta, rubrica, null, titular, grupo, Collections.nCopies(12, new BigDecimal(mensal)));
    }

    private void contrato(String credor, Conta conta, String parcela, int parcelas, StatusContrato status, LocalDate inicio) {
        contratoService.criar(new ContratoRequest(credor, null, conta.getId(), Titularidade.RAFAEL, null,
                new BigDecimal("50000.00"), new BigDecimal(parcela), parcelas, new BigDecimal("1.50"), inicio, status,
                LocalDate.of(2027, 1, 1), null, null, false));
    }

    private static PremissaProjecaoRequest premissa(String receitas, String despesas, String amortizacao) {
        return new PremissaProjecaoRequest(new BigDecimal(receitas), new BigDecimal(despesas), new BigDecimal(amortizacao));
    }
}
