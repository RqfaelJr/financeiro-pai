package junior.rafael.financeiro.orcamento;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.repository.PremissaProjecaoRepository;
import junior.rafael.financeiro.request.PremissaProjecaoRequest;
import junior.rafael.financeiro.response.PremissaProjecaoResponse;
import junior.rafael.financeiro.service.ProjecaoTrienalService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Projeção trienal AFO (Manual 2.1.2 e 5.4): premissas por exercício e projeção 2027–2029. */
@IntegrationTest
@AutoConfigureMockMvc
class ProjecaoTrienalTest {

    @Autowired
    ProjecaoTrienalService projecaoService;
    @Autowired
    PremissaProjecaoRepository premissaRepository;
    @Autowired
    MockMvc mvc;

    @Test
    void premissasSemRegistroUsamOsPadroesDaPlanilha() {
        PremissaProjecaoResponse p = projecaoService.premissas(2027);

        assertThat(p.exercicio()).isEqualTo(2027);
        assertThat(p.taxaReceitas()).isEqualByComparingTo("0.045");
        assertThat(p.taxaDespesas()).isEqualByComparingTo("0.045");
        assertThat(p.amortizacaoExtraAnual()).isEqualByComparingTo("0");
        assertThat(p.gravada()).isFalse();
    }

    @Test
    void salvarPremissasGravaEAtualiza() {
        projecaoService.salvarPremissas(2027, premissa("0.05", "0.04", "1000.00"));
        projecaoService.salvarPremissas(2027, premissa("0.045", "0.045", "1000.00"));

        PremissaProjecaoResponse p = projecaoService.premissas(2027);
        assertThat(p.taxaReceitas()).isEqualByComparingTo("0.045");
        assertThat(p.taxaDespesas()).isEqualByComparingTo("0.045");
        assertThat(p.amortizacaoExtraAnual()).isEqualByComparingTo("1000.00");
        assertThat(p.gravada()).isTrue();
        assertThat(premissaRepository.count()).isEqualTo(1);
    }

    @Test
    void premissaInvalidaDa422() throws Exception {
        mvc.perform(put("/api/v1/projecao/premissas").param("exercicio", "2027").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taxaReceitas\":-1,\"taxaDespesas\":0.045,\"amortizacaoExtraAnual\":0}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(put("/api/v1/projecao/premissas").param("exercicio", "2027").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"taxaReceitas\":0.045,\"taxaDespesas\":0.045,\"amortizacaoExtraAnual\":-1}"))
                .andExpect(status().isUnprocessableEntity());
        mvc.perform(get("/api/v1/projecao/premissas").param("exercicio", "2027"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.gravada").value(false));
    }

    private static PremissaProjecaoRequest premissa(String receitas, String despesas, String amortizacao) {
        return new PremissaProjecaoRequest(new BigDecimal(receitas), new BigDecimal(despesas), new BigDecimal(amortizacao));
    }
}
