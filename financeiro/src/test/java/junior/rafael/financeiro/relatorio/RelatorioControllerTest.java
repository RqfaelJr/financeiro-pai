package junior.rafael.financeiro.relatorio;

import com.fasterxml.jackson.databind.ObjectMapper;
import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.importacao.ImportacaoService;
import junior.rafael.financeiro.importacao.PacoteCargaInicial;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.io.InputStream;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class RelatorioControllerTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ImportacaoService importacaoService;
    @Autowired
    ObjectMapper objectMapper;

    @BeforeEach
    void carga() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/carga/pacote-carga-inicial-2027.json")) {
            importacaoService.importar(objectMapper.readValue(in, PacoteCargaInicial.class), false);
        }
    }

    @Test
    void emiteBalanceteRazaoEBalancoComFiltroDeTitularidade() throws Exception {
        mvc.perform(get("/api/v1/relatorios/balancete")
                        .param("inicio", "2027-01-01").param("fim", "2027-01-31").param("titularidade", "MARISA"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titularidade").value("MARISA"))
                .andExpect(jsonPath("$.equilibrado").value(true));

        mvc.perform(get("/api/v1/relatorios/razao")
                        .param("conta", "1.1.1.01").param("inicio", "2027-01-01").param("fim", "2027-01-31"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.linhas.length()").value(4));

        mvc.perform(get("/api/v1/relatorios/bp").param("data", "2027-01-31").param("titularidade", "CONSOLIDADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.titularidade").doesNotExist())
                .andExpect(jsonPath("$.equilibrado").value(true));
    }

    @Test
    void previstoRealizadoPorContaEMes() throws Exception {
        mvc.perform(get("/api/v1/relatorios/previsto-realizado").param("exercicio", "2027").param("titularidade", "RAFAEL"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].mes").value(1))
                .andExpect(jsonPath("$[11].mes").value(12))
                .andExpect(jsonPath("$[0].codigoConta").exists());
        mvc.perform(get("/api/v1/relatorios/previsto-realizado").param("exercicio", "1999"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.codigo").value("EXERCICIO_INVALIDO"));
    }

    @Test
    void sobreOSistemaMostraAsVersoesCompativeis() throws Exception {
        mvc.perform(get("/api/v1/sistema/sobre"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.exercicioBase").value(2027))
                .andExpect(jsonPath("$.manualRegras").value("v1.9"))
                .andExpect(jsonPath("$.pcasp").value("v1.2"))
                .andExpect(jsonPath("$.orcamento").value("v1.2"))
                .andExpect(jsonPath("$.planilha").value("v1.7"))
                .andExpect(jsonPath("$.modoEnsaio").value(false))
                .andExpect(jsonPath("$.changelog[0].itens").isNotEmpty());
    }

    @Test
    void titularidadeDesconhecidaRetorna422() throws Exception {
        mvc.perform(get("/api/v1/relatorios/bp").param("data", "2027-01-31").param("titularidade", "FULANO"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.codigo").value("TITULARIDADE_INVALIDA"));
    }

    @Test
    void dataMalformadaRetorna422() throws Exception {
        mvc.perform(get("/api/v1/relatorios/bp").param("data", "31/01/2027"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.codigo").value("ENTRADA_INVALIDA"));
    }

    @Test
    void corpoComEnumInvalidoRetorna422() throws Exception {
        mvc.perform(post("/api/v1/lancamentos").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data\":\"2027-01-05\",\"titularidade\":\"FULANO\",\"partidas\":[]}"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.codigo").value("ENTRADA_INVALIDA"));
    }
}
