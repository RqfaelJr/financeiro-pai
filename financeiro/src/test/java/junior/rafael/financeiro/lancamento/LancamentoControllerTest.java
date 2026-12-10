package junior.rafael.financeiro.lancamento;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.repository.ContaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static junior.rafael.financeiro.support.Contas.analitica;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class LancamentoControllerTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ContaRepository contaRepository;

    @Test
    void criaLancamentoEListaComAsPartidas() throws Exception {
        Conta banco = analitica(contaRepository, "1.1.1.01", "Banco do Brasil — Conta Corrente");
        Conta salario = analitica(contaRepository, "4.1.1.01", "Salários ou Rendas");

        mvc.perform(post("/api/v1/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(json(banco, salario, "100.00", "100.00")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.partidas.length()").value(2))
                .andExpect(jsonPath("$.partidas[0].codigoConta").value("1.1.1.01"));

        mvc.perform(get("/api/v1/lancamentos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1));
    }

    @Test
    void lancamentoDesbalanceadoRetorna422() throws Exception {
        Conta banco = analitica(contaRepository, "1.1.1.01", "Banco do Brasil — Conta Corrente");
        Conta salario = analitica(contaRepository, "4.1.1.01", "Salários ou Rendas");

        mvc.perform(post("/api/v1/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content(json(banco, salario, "100.00", "90.00")))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.codigo").value("PARTIDAS_DESBALANCEADAS"));
    }

    private static String json(Conta debito, Conta credito, String valorD, String valorC) {
        return """
                {"data":"2027-01-05","historico":"Folha","titularidade":"RAFAEL","categoria":"Salário",
                 "partidas":[{"contaId":%d,"natureza":"D","valor":%s},{"contaId":%d,"natureza":"C","valor":%s}]}
                """.formatted(debito.getId(), valorD, credito.getId(), valorC);
    }
}
