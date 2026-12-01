package junior.rafael.financeiro.contrato;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.service.ContaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.closeTo;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class ContratoControllerTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ContaService contaService;

    @Test
    void cadastraContratoConsultaAvalancheEPagaParcela() throws Exception {
        Conta banco = contaService.criar(new ContaRequest("1.1.1.01", "Banco do Brasil", ClassificacaoDfc.NAO_SE_APLICA, null, null));
        Conta emprestimos = contaService.criar(new ContaRequest("2.1.1.01", "Empréstimos", ClassificacaoDfc.FINANCIAMENTO, null, null));

        String corpo = mvc.perform(post("/api/v1/contratos").contentType(MediaType.APPLICATION_JSON).content("""
                        {"credor":"Crédito Salário BB","numeroContrato":"123","contaId":%d,"titularidade":"RAFAEL",
                         "valorOriginal":10000,"saldoDevedorInicial":10000,"valorParcela":1000,"parcelasAVencer":12,
                         "taxaMensal":6.81,"status":"ATIVO","dataContratacao":"2027-01-01"}
                        """.formatted(emprestimos.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.saldoAtual").value(10000))
                .andReturn().getResponse().getContentAsString();
        long id = Long.parseLong(corpo.replaceAll(".*\"id\":(\\d+).*", "$1"));

        mvc.perform(get("/api/v1/contratos/avalanche").param("referencia", "2027-01-15"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.ativos[0].credor").value("Crédito Salário BB"));

        mvc.perform(get("/api/v1/contratos/{id}/pagamentos/sugestao", id).param("data", "2027-01-10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.juros").value(closeTo(681.0, 0.001)))
                .andExpect(jsonPath("$.amortizacao").value(closeTo(319.0, 0.001)));

        mvc.perform(post("/api/v1/contratos/{id}/pagamentos", id).contentType(MediaType.APPLICATION_JSON).content("""
                        {"data":"2027-01-10","contaPagamentoId":%d}
                        """.formatted(banco.getId())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.origem").value("PAGAMENTO_PARCELA"))
                .andExpect(jsonPath("$.partidas.length()").value(3))
                .andExpect(jsonPath("$.partidas[0].contratoId").value(id));
    }
}
