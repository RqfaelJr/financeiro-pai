package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.repository.ContaRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class ImportacaoControllerTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ContaRepository contaRepository;

    @Test
    void simulaImportaEAjustaSaldoInicial() throws Exception {
        String pacote = fixture();

        mvc.perform(post("/api/v1/importacao/pacote-carga-inicial").param("simular", "true")
                        .contentType(MediaType.APPLICATION_JSON).content(pacote))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulacao").value(true))
                .andExpect(jsonPath("$.contratos.length()").value(8));
        assertThat(contaRepository.count()).isZero();

        mvc.perform(post("/api/v1/importacao/pacote-carga-inicial")
                        .contentType(MediaType.APPLICATION_JSON).content(pacote))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.simulacao").value(false))
                .andExpect(jsonPath("$.contasCriadas").value(32));

        Long banco = contaRepository.findByCodigo("1.1.1.01").orElseThrow().getId();
        mvc.perform(put("/api/v1/contas/{id}/saldo-inicial", banco).contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"titularidade":"COMUM","valor":1500.00}
                                """))
                .andExpect(status().isNoContent());
    }

    private String fixture() throws Exception {
        try (InputStream in = getClass().getResourceAsStream("/carga/pacote-carga-inicial-2027.json")) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
