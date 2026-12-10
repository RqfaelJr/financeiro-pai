package junior.rafael.financeiro.orcamento;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.service.ContaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static junior.rafael.financeiro.support.PlanilhaOrcamento.todos;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class OrcamentoControllerTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ContaService contaService;

    @Test
    void importaPlanilhaConsultaGradeEditaComMotivo() throws Exception {
        contaService.criar(new ContaRequest("4.1.1.01", "Salários — Rafael", ClassificacaoDfc.OPERACIONAL, null, Titularidade.RAFAEL));
        Conta saude = contaService.criar(new ContaRequest("3.4.2.03", "Farmácia eventual", ClassificacaoDfc.OPERACIONAL, null, Titularidade.COMUM, true));
        byte[] xlsx = new junior.rafael.financeiro.support.PlanilhaOrcamento()
                .secao("4.0.0.00", "1. RECEITAS LÍQUIDAS (CLASSE 4 — VPA)")
                .item("4.1.1.01", "Salário", todos(5000))
                .total("TOTAL RECEITAS LÍQUIDAS (A)", todos(5000))
                .bytes();

        mvc.perform(post("/api/v1/importacao/orcamento").param("exercicio", "2027").param("simular", "true")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM).content(xlsx))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulacao").value(true))
                .andExpect(jsonPath("$.itensCriados").value(1));
        mvc.perform(post("/api/v1/importacao/orcamento").param("exercicio", "2027")
                        .contentType(MediaType.APPLICATION_OCTET_STREAM).content(xlsx))
                .andExpect(status().isOk());

        String corpo = mvc.perform(post("/api/v1/orcamento/itens").contentType(MediaType.APPLICATION_JSON).content("""
                        {"exercicio":2027,"contaId":%d,"rubrica":"Farmácia","grupo":"GASTO_VARIAVEL",
                         "valores":[100,100,100,100,100,100,100,100,100,100,100,100],"motivo":"Teto"}
                        """.formatted(saude.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.total").value(1200))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(corpo.replaceAll("^\\{\"id\":(\\d+).*", "$1"));

        mvc.perform(put("/api/v1/orcamento/itens/{id}", id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"exercicio":2027,"contaId":%d,"rubrica":"Farmácia","grupo":"GASTO_VARIAVEL",
                         "valores":[100,100,100,100,100,100,100,100,100,100,100,200]}
                        """.formatted(saude.getId())))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("MOTIVO_OBRIGATORIO"));

        mvc.perform(get("/api/v1/orcamento").param("exercicio", "2027").param("titularidade", "CONSOLIDADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.itens.length()").value(2))
                .andExpect(jsonPath("$.totais.GASTO_VARIAVEL[0]").value(100))
                .andExpect(jsonPath("$.resultado[0]").value(4900));
        mvc.perform(get("/api/v1/orcamento/alteracoes").param("exercicio", "2027"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(12));
    }
}
