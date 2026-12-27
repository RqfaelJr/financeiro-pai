package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.IntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Histórico de Importações / Cargas: formato, escopo, arquivo e resumo; prévia não entra; recusa fica registrada. */
@IntegrationTest
@AutoConfigureMockMvc
class HistoricoImportacaoTest {

    @Autowired
    MockMvc mvc;

    @Test
    void registraImportacaoConcluidaERecusadaMasNaoAPrevia() throws Exception {
        mvc.perform(post("/api/v1/importacao/plano-contas").param("simular", "true").param("arquivo", "plano.csv")
                        .contentType("text/csv;charset=UTF-8").content(ImportacaoCsvTest.PLANO.getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/importacao/plano-contas").param("arquivo", "plano.csv")
                        .contentType("text/csv;charset=UTF-8").content(ImportacaoCsvTest.PLANO.getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isOk());
        mvc.perform(post("/api/v1/importacao/cim").param("arquivo", "export_controle_mari_2027.csv")
                        .contentType("text/csv").content("cabecalho;errado\n".getBytes(StandardCharsets.UTF_8)))
                .andExpect(status().isUnprocessableEntity());

        mvc.perform(get("/api/v1/importacao/historico"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(2))
                .andExpect(jsonPath("$[0].formato").value("CSV"))
                .andExpect(jsonPath("$[0].escopo").value("CIM / FCCP Marisa"))
                .andExpect(jsonPath("$[0].status").value("RECUSADA"))
                .andExpect(jsonPath("$[0].resumo").value(containsString("cabeçalho")))
                .andExpect(jsonPath("$[1].escopo").value("Plano de Contas"))
                .andExpect(jsonPath("$[1].nomeArquivo").value("plano.csv"))
                .andExpect(jsonPath("$[1].status").value("CONCLUIDA"))
                .andExpect(jsonPath("$[1].resumo").value(containsString("conta(s) criada(s)")));
    }

    @Test
    void pacoteJsonListaOsModulosQueEntraram() throws Exception {
        String pacote = new String(getClass().getResourceAsStream("/carga/pacote-carga-inicial-2027.json").readAllBytes(),
                StandardCharsets.UTF_8);
        mvc.perform(post("/api/v1/importacao/pacote-carga-inicial").param("arquivo", "pacote-carga-inicial-2027-v5.json")
                        .contentType("application/json").content(pacote))
                .andExpect(status().isOk());

        mvc.perform(get("/api/v1/importacao/historico"))
                .andExpect(jsonPath("$[0].formato").value("JSON"))
                .andExpect(jsonPath("$[0].escopo").value(containsString("Plano de Contas")))
                .andExpect(jsonPath("$[0].escopo").value(containsString("Saldos iniciais")))
                .andExpect(jsonPath("$[0].escopo").value(containsString("Contratos")))
                .andExpect(jsonPath("$[0].nomeArquivo").value("pacote-carga-inicial-2027-v5.json"));
    }
}
