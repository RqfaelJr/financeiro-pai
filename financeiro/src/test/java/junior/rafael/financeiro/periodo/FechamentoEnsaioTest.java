package junior.rafael.financeiro.periodo;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.RelogioDeTeste;
import junior.rafael.financeiro.request.FechamentoRequest;
import junior.rafael.financeiro.response.PreValidacaoFechamentoResponse;
import junior.rafael.financeiro.service.FechamentoService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.TestPropertySource;

import java.time.LocalDate;
import java.time.YearMonth;

import static org.assertj.core.api.Assertions.assertThat;

/** Modo ensaio (scf.ensaio=true): fecha mês em andamento e avisa na pré-validação. */
@IntegrationTest
@TestPropertySource(properties = "scf.ensaio=true")
class FechamentoEnsaioTest {

    @Autowired
    FechamentoService fechamentoService;
    @Autowired
    RelogioDeTeste relogio;

    @AfterEach
    void relogioPadrao() {
        relogio.voltarAoPadrao();
    }

    @Test
    void modoEnsaioDesligaATravaDeDataEAvisa() {
        relogio.hoje(LocalDate.of(2026, 12, 22));
        YearMonth jan = YearMonth.of(2027, 1);

        PreValidacaoFechamentoResponse v = fechamentoService.preValidacao(jan);

        PreValidacaoFechamentoResponse.Verificacao data = v.bloqueios().stream()
                .filter(b -> b.codigo().equals("DATA")).findFirst().orElseThrow();
        assertThat(data.ok()).isTrue();
        assertThat(data.detalhe()).contains("modo ensaio");
        assertThat(fechamentoService.fechar(jan, new FechamentoRequest(true, true))).startsWith("SCF-2027-01-");
    }
}
