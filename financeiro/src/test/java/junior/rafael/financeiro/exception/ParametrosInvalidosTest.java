package junior.rafael.financeiro.exception;

import junior.rafael.financeiro.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Parâmetros inválidos respondem 422 com {codigo, mensagem}, nunca 500. */
@IntegrationTest
@AutoConfigureMockMvc
class ParametrosInvalidosTest {

    @Autowired
    MockMvc mvc;

    @Test
    void titularidadeEmMinusculasEhAceita() throws Exception {
        mvc.perform(get("/api/v1/projecao/trienal").param("exercicio", "2027").param("titularidade", "rafael"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titularidade").value("RAFAEL"));
        mvc.perform(get("/api/v1/exportacao/pacote-auditoria").param("exercicio", "2027").param("titularidade", "consolidado"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/v1/orcamento").param("exercicio", "2027").param("titularidade", "marisa"))
                .andExpect(status().isOk());
    }

    @Test
    void titularidadeDesconhecidaDa422() throws Exception {
        for (String url : new String[]{"/api/v1/orcamento", "/api/v1/lancamentos", "/api/v1/exportacao/pacote-auditoria",
                "/api/v1/projecao/trienal"}) {
            mvc.perform(get(url).param("exercicio", "2027").param("titularidade", "X"))
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.codigo").value("TITULARIDADE_INVALIDA"));
        }
    }

    @Test
    void exercicioForaDaFaixaDa422() throws Exception {
        mvc.perform(get("/api/v1/exportacao/pacote-auditoria").param("exercicio", "0"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("EXERCICIO_INVALIDO"));
        mvc.perform(get("/api/v1/exportacao/pacote-auditoria/bo.csv").param("exercicio", "99999"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/projecao/premissas").param("exercicio", "99999"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(put("/api/v1/projecao/premissas").param("exercicio", "0").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taxaReceitas\":0.045,\"taxaDespesas\":0.045,\"amortizacaoExtraAnual\":0}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/projecao/trienal").param("exercicio", "99999"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("EXERCICIO_INVALIDO"));
    }

    @Test
    void premissaGiganteDa422() throws Exception {
        mvc.perform(put("/api/v1/projecao/premissas").param("exercicio", "2027").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taxaReceitas\":1000,\"taxaDespesas\":0.045,\"amortizacaoExtraAnual\":0}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("PREMISSA_INVALIDA"));
        mvc.perform(put("/api/v1/projecao/premissas").param("exercicio", "2027").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taxaReceitas\":0.045,\"taxaDespesas\":0.045,\"amortizacaoExtraAnual\":10000000000000}"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("PREMISSA_INVALIDA"));
    }
}
