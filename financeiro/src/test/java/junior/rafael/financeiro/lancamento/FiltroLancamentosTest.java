package junior.rafael.financeiro.lancamento;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.FiltroLancamentos;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.LancamentoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class FiltroLancamentosTest {

    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContaService contaService;
    @Autowired
    ContaRepository contaRepository;
    @Autowired
    MockMvc mvc;

    Conta banco;
    Conta va;
    Conta salario;
    Conta luz;
    Conta mercadoVa;

    @BeforeEach
    void dados() {
        banco = conta("1.1.1.01", "Banco do Brasil");
        va = conta("1.1.2.01", "Cartão VA");
        salario = conta("4.1.1.01", "Salários — Rafael");
        luz = conta("3.1.2.01", "Energia Elétrica");
        mercadoVa = conta("3.3.2.02", "Supermercado — VA");
        lancar(LocalDate.of(2027, 1, 5), Titularidade.RAFAEL, "Folha de janeiro", banco, salario, "5000.00");
        lancar(LocalDate.of(2027, 1, 12), Titularidade.COMUM, "Celesc — conta de energia", luz, banco, "658.00");
        lancar(LocalDate.of(2027, 1, 20), Titularidade.COMUM, "Supermercado Angeloni", mercadoVa, va, "320.00");
        lancar(LocalDate.of(2027, 2, 12), Titularidade.COMUM, "CELESC fevereiro", luz, banco, "549.00");
    }

    @Test
    void semFiltroTrazTudoDoMaisRecenteParaOMaisAntigo() {
        assertThat(historicos(new FiltroLancamentos(null, null, null, null, null, null)))
                .containsExactly("CELESC fevereiro", "Supermercado Angeloni", "Celesc — conta de energia", "Folha de janeiro");
    }

    @Test
    void periodoComDatasInclusivas() {
        assertThat(historicos(new FiltroLancamentos(LocalDate.of(2027, 1, 12), LocalDate.of(2027, 1, 20), null, null, null, null)))
                .containsExactly("Supermercado Angeloni", "Celesc — conta de energia");
    }

    @Test
    void titularidade() {
        assertThat(historicos(new FiltroLancamentos(null, null, Titularidade.RAFAEL, null, null, null)))
                .containsExactly("Folha de janeiro");
    }

    @Test
    void contaEmQualquerLadoOuSoNoDebitoOuSoNoCredito() {
        assertThat(historicos(new FiltroLancamentos(null, null, null, banco.getId(), null, null)))
                .containsExactly("CELESC fevereiro", "Celesc — conta de energia", "Folha de janeiro");
        assertThat(historicos(new FiltroLancamentos(null, null, null, banco.getId(), Natureza.D, null)))
                .containsExactly("Folha de janeiro");
        assertThat(historicos(new FiltroLancamentos(null, null, null, banco.getId(), Natureza.C, null)))
                .containsExactly("CELESC fevereiro", "Celesc — conta de energia");
    }

    @Test
    void contaSinteticaIncluiAsFilhas() {
        Conta disponibilidades = contaRepository.findByCodigo("1.1").orElseThrow();

        assertThat(historicos(new FiltroLancamentos(null, null, null, disponibilidades.getId(), Natureza.C, null)))
                .containsExactly("CELESC fevereiro", "Supermercado Angeloni", "Celesc — conta de energia");
    }

    @Test
    void buscaNoHistoricoIgnoraMaiusculasEAcentos() {
        assertThat(historicos(new FiltroLancamentos(null, null, null, null, null, "celesc")))
                .containsExactly("CELESC fevereiro", "Celesc — conta de energia");
        assertThat(historicos(new FiltroLancamentos(null, null, null, null, null, "ENERGIA")))
                .containsExactly("Celesc — conta de energia");
        assertThat(historicos(new FiltroLancamentos(null, null, null, null, null, "supermércado angeloni")))
                .containsExactly("Supermercado Angeloni");
    }

    @Test
    void filtrosCombinadosPelaApi() throws Exception {
        mvc.perform(get("/api/v1/lancamentos").param("inicio", "2027-01-01").param("fim", "2027-01-31")
                        .param("titularidade", "COMUM").param("contaId", luz.getId().toString()).param("texto", "celesc"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].historico").value("Celesc — conta de energia"));
        mvc.perform(get("/api/v1/lancamentos").param("titularidade", "CONSOLIDADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4));
    }

    private List<String> historicos(FiltroLancamentos filtro) {
        return lancamentoService.listar(filtro).stream().map(Lancamento::getHistorico).toList();
    }

    private void lancar(LocalDate data, Titularidade titular, String historico, Conta debito, Conta credito, String valor) {
        lancamentoService.criar(new LancamentoRequest(data, historico, titular, null, null, List.of(
                new PartidaRequest(debito.getId(), Natureza.D, new BigDecimal(valor)),
                new PartidaRequest(credito.getId(), Natureza.C, new BigDecimal(valor)))));
    }

    private Conta conta(String codigo, String titulo) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.NAO_SE_APLICA, null, null));
    }
}
