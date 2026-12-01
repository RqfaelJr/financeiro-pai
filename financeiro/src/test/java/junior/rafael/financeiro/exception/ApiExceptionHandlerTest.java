package junior.rafael.financeiro.exception;

import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApiExceptionHandlerTest {

    @RestController
    static class ControllerDeTeste {
        @GetMapping("/regra")
        void regra() {
            throw new RegraContabilException("PARTIDAS_DESBALANCEADAS", "Soma dos débitos difere da soma dos créditos");
        }

        @GetMapping("/inexistente")
        void inexistente() {
            throw new RecursoNaoEncontradoException("Conta 9.9.9.99 não encontrada");
        }
    }

    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new ControllerDeTeste())
            .setControllerAdvice(new ApiExceptionHandler())
            .build();

    @Test
    void regraContabilVioladaRetorna422ComCodigoEMensagem() throws Exception {
        mvc.perform(get("/regra"))
                .andExpect(status().is(422))
                .andExpect(jsonPath("$.codigo").value("PARTIDAS_DESBALANCEADAS"))
                .andExpect(jsonPath("$.mensagem").value("Soma dos débitos difere da soma dos créditos"));
    }

    @Test
    void recursoInexistenteRetorna404() throws Exception {
        mvc.perform(get("/inexistente"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.codigo").value("NAO_ENCONTRADO"))
                .andExpect(jsonPath("$.mensagem").value("Conta 9.9.9.99 não encontrada"));
    }
}
