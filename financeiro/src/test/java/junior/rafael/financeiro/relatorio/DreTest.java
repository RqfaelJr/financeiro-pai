package junior.rafael.financeiro.relatorio;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.EstornoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.DreResponse;
import junior.rafael.financeiro.response.DreResponse.LinhaDre;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.RelatorioService;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class DreTest {

    @Autowired
    RelatorioService relatorioService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContaService contaService;
    @Autowired
    MockMvc mvc;

    Conta banco;
    Conta salarioRafael;
    Conta salarioMarisa;
    Conta extras;
    Conta pensao;
    Conta luz;
    Conta combustivel;
    Conta juros;

    @BeforeEach
    void dados() {
        banco = conta("1.1.1.01", "Banco do Brasil");
        salarioRafael = conta("4.1.1.01", "Salários — Rafael");
        salarioMarisa = conta("4.1.1.02", "Salários — Marisa");
        extras = conta("4.2.1.01", "Rendas Extras");
        pensao = conta("3.1.1.01", "Pensões Fixas Obrigatórias");
        luz = conta("3.1.2.01", "Energia Elétrica");
        combustivel = conta("3.2.1.01", "Combustível");
        juros = conta("3.5.1.01", "Juros, Encargos Financeiros e IOF"); // sem movimento: some da DRE

        receber(LocalDate.of(2027, 1, 5), Titularidade.RAFAEL, salarioRafael, "6452.08");
        receber(LocalDate.of(2027, 1, 5), Titularidade.MARISA, salarioMarisa, "2600.00");
        pagar(LocalDate.of(2027, 1, 10), Titularidade.RAFAEL, pensao, "366.24");
        pagar(LocalDate.of(2027, 1, 12), Titularidade.COMUM, luz, "658.00");
        pagar(LocalDate.of(2027, 1, 15), Titularidade.RAFAEL, combustivel, "800.00");
        receber(LocalDate.of(2027, 2, 5), Titularidade.RAFAEL, salarioRafael, "6452.08");
        receber(LocalDate.of(2027, 3, 20), Titularidade.RAFAEL, extras, "3000.00");
        pagar(LocalDate.of(2027, 3, 12), Titularidade.COMUM, luz, "617.00");
    }

    @Test
    void dreDoMesComNumeracaoHierarquicaEResultado() {
        DreResponse dre = relatorioService.dre(Periodicidade.MES, 2027, 1, null);

        assertThat(dre.inicio()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(dre.fim()).isEqualTo(LocalDate.of(2027, 1, 31));
        assertThat(dre.linhas()).extracting(LinhaDre::referencia).containsExactly(
                "1", "1.1", "1.1.1", "1.1.2", "2", "2.1", "2.1.1", "2.1.2", "2.2", "2.2.1");
        assertThat(linha(dre, "1").titulo()).isEqualTo("RECEITAS (VPA)");
        assertThat(linha(dre, "1.1").codigoConta()).isEqualTo("4.1");
        assertThat(linha(dre, "1.1").titulo()).isEqualTo("Remuneração Ordinária");
        assertThat(linha(dre, "1.1.2").codigoConta()).isEqualTo("4.1.1.02");
        assertThat(linha(dre, "1.1").valor()).isEqualByComparingTo("9052.08");
        assertThat(linha(dre, "2.1").valor()).isEqualByComparingTo("1024.24");
        assertThat(linha(dre, "2.2.1").titulo()).isEqualTo("Combustível");
        assertThat(dre.totalReceitas()).isEqualByComparingTo("9052.08");
        assertThat(dre.totalDespesas()).isEqualByComparingTo("1824.24");
        assertThat(dre.resultado()).isEqualByComparingTo("7227.84");
    }

    @Test
    void referenciaDoGrupoSegueOCodigoContabilMesmoSemOsGruposAnteriores() {
        DreResponse marco = relatorioService.dre(Periodicidade.MES, 2027, 3, null);

        // 4.2 continua 1.2 e 3.1 continua 2.1 mesmo sem 4.1 em março
        assertThat(marco.linhas()).extracting(LinhaDre::referencia).contains("1.2", "1.2.1", "2.1", "2.1.2");
        assertThat(linha(marco, "2.1.2").codigoConta()).isEqualTo("3.1.2.01");
    }

    @Test
    void trimestreAnoEAcumuladoNoAno() {
        DreResponse marco = relatorioService.dre(Periodicidade.MES, 2027, 3, null);
        assertThat(marco.resultado()).isEqualByComparingTo("2383.00");
        assertThat(marco.resultadoAcumulado()).isEqualByComparingTo("16062.92"); // jan + fev + mar
        assertThat(linha(marco, "2.1.2").acumulado()).isEqualByComparingTo("1275.00");

        DreResponse trimestre = relatorioService.dre(Periodicidade.TRIMESTRE, 2027, 1, null);
        assertThat(trimestre.inicio()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(trimestre.fim()).isEqualTo(LocalDate.of(2027, 3, 31));
        assertThat(trimestre.resultado()).isEqualByComparingTo("16062.92");

        DreResponse ano = relatorioService.dre(Periodicidade.ANO, 2027, null, null);
        assertThat(ano.fim()).isEqualTo(LocalDate.of(2027, 12, 31));
        assertThat(ano.resultado()).isEqualByComparingTo("16062.92");
        // A DRE do ano é o resultado do exercício que o BP leva ao PL
        assertThat(ano.resultado()).isEqualByComparingTo(
                relatorioService.balancoPatrimonial(LocalDate.of(2027, 12, 31), null).resultadoExercicio());
    }

    @Test
    void filtroDeTitular() {
        DreResponse marisa = relatorioService.dre(Periodicidade.MES, 2027, 1, Titularidade.MARISA);

        assertThat(marisa.totalReceitas()).isEqualByComparingTo("2600.00");
        assertThat(marisa.totalDespesas()).isEqualByComparingTo("0");
        assertThat(marisa.linhas()).extracting(LinhaDre::referencia).containsExactly("1", "1.1", "1.1.2");
    }

    @Test
    void estornoSaiDoResultado() {
        Lancamento luz2 = pagar(LocalDate.of(2027, 1, 20), Titularidade.COMUM, luz, "100.00");
        lancamentoService.estornar(luz2.getId(), new EstornoRequest(LocalDate.of(2027, 1, 21), "Duplicado"));

        assertThat(relatorioService.dre(Periodicidade.MES, 2027, 1, null).totalDespesas()).isEqualByComparingTo("1824.24");
    }

    @Test
    void periodoForaDaPeriodicidadeERecusado() {
        assertThatThrownBy(() -> relatorioService.dre(Periodicidade.MES, 2027, 13, null))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "PERIODO_INVALIDO");
        assertThatThrownBy(() -> relatorioService.dre(Periodicidade.TRIMESTRE, 2027, 5, null))
                .isInstanceOf(RegraContabilException.class)
                .hasFieldOrPropertyWithValue("codigo", "PERIODO_INVALIDO");
    }

    @Test
    void dreNaApi() throws Exception {
        mvc.perform(get("/api/v1/relatorios/dre").param("periodicidade", "TRIMESTRE").param("ano", "2027")
                        .param("periodo", "1").param("titularidade", "CONSOLIDADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.resultado").value(16062.92))
                .andExpect(jsonPath("$.linhas[0].referencia").value("1"));
    }

    private static LinhaDre linha(DreResponse dre, String referencia) {
        return dre.linhas().stream().filter(l -> l.referencia().equals(referencia)).findFirst().orElseThrow();
    }

    private void receber(LocalDate data, Titularidade titular, Conta receita, String valor) {
        lancar(data, titular, banco, receita, valor);
    }

    private Lancamento pagar(LocalDate data, Titularidade titular, Conta despesa, String valor) {
        return lancar(data, titular, despesa, banco, valor);
    }

    private Lancamento lancar(LocalDate data, Titularidade titular, Conta debito, Conta credito, String valor) {
        return lancamentoService.criar(new LancamentoRequest(data, "Teste", titular, null, null, List.of(
                new PartidaRequest(debito.getId(), Natureza.D, new BigDecimal(valor)),
                new PartidaRequest(credito.getId(), Natureza.C, new BigDecimal(valor)))));
    }

    private Conta conta(String codigo, String titulo) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.OPERACIONAL, null, null));
    }
}
