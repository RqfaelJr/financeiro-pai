package junior.rafael.financeiro.conta;

import junior.rafael.financeiro.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class ContaControllerTest {

    @Autowired
    MockMvc mvc;

    @Test
    void criaContaEListaOPlanoComAsSinteticas() throws Exception {
        mvc.perform(post("/api/v1/contas").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"1.1.1.01","titulo":"Banco do Brasil — Conta Corrente","classificacaoDfc":"OPERACIONAL"}
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.codigo").value("1.1.1.01"))
                .andExpect(jsonPath("$.codigoPai").value("1.1.1"))
                .andExpect(jsonPath("$.movimentada").value(false));

        mvc.perform(get("/api/v1/contas"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(4))
                .andExpect(jsonPath("$[0].codigo").value("1"));

        mvc.perform(get("/api/v1/contas").param("lancaveis", "true"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].tipo").value("ANALITICA"));
    }

    @Test
    void codigoInvalidoRetorna422() throws Exception {
        mvc.perform(post("/api/v1/contas").contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"codigo":"9.9","titulo":"x"}
                                """))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.codigo").value("CODIGO_INVALIDO"));
    }
}
