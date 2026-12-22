package junior.rafael.financeiro.periodo;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.LancamentoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@IntegrationTest
@AutoConfigureMockMvc
class PeriodoControllerTest {

    @Autowired
    MockMvc mvc;
    @Autowired
    ContaService contaService;
    @Autowired
    LancamentoService lancamentoService;

    @Test
    void fechaMesEstornaNoMesSeguinteEReabreComJustificativa() throws Exception {
        Conta banco = contaService.criar(new ContaRequest("1.1.1.01", "Banco", ClassificacaoDfc.NAO_SE_APLICA, null, null));
        Conta luz = contaService.criar(new ContaRequest("3.1.2.01", "Energia", ClassificacaoDfc.OPERACIONAL, null, null));
        Lancamento l = lancamentoService.criar(new LancamentoRequest(LocalDate.of(2027, 1, 10), "Celesc", Titularidade.COMUM,
                null, null, List.of(new PartidaRequest(luz.getId(), Natureza.D, new BigDecimal("300.00")),
                new PartidaRequest(banco.getId(), Natureza.C, new BigDecimal("300.00")))));

        // Conta com lançamento sai do plano por inativação: a listagem avisa a tela
        mvc.perform(get("/api/v1/contas"))
                .andExpect(jsonPath("$[?(@.codigo == '1.1.1.01')].movimentada").value(true));

        mvc.perform(get("/api/v1/periodos/2027-01/pre-validacao"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.podeFechar").value(true))
                .andExpect(jsonPath("$.bloqueios.length()").value(8))
                .andExpect(jsonPath("$.resumo.saldoBanco").value(-300.00));
        mvc.perform(post("/api/v1/periodos/2027-01/fechar"))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("CONCILIACAO_OBRIGATORIA"));
        mvc.perform(post("/api/v1/periodos/2027-01/fechar").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"saldoBancoConferido\":true,\"parcelasConferidas\":true}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.protocolo").value(org.hamcrest.Matchers.matchesPattern("SCF-2027-01-[A-Z2-9]{6}")))
                .andExpect(jsonPath("$.fechados[0]").value("2027-01"))
                .andExpect(jsonPath("$.historico[0].protocolo").exists())
                .andExpect(jsonPath("$.backup.ok").exists());
        mvc.perform(delete("/api/v1/lancamentos/{id}", l.getId()))
                .andExpect(status().isUnprocessableEntity())
                .andExpect(jsonPath("$.codigo").value("PERIODO_FECHADO"));

        mvc.perform(post("/api/v1/lancamentos/{id}/estorno", l.getId()).contentType(MediaType.APPLICATION_JSON)
                        .content("{\"data\":\"2027-02-02\",\"motivo\":\"Valor errado\"}"))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.origem").value("ESTORNO"))
                .andExpect(jsonPath("$.estornoDeId").value(l.getId()));
        mvc.perform(get("/api/v1/lancamentos"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[?(@.id == %d)].estornado".formatted(l.getId())).value(true));

        mvc.perform(post("/api/v1/periodos/2027-01/reabrir").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"justificativa\":\"Conferência do extrato\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fechados.length()").value(0))
                .andExpect(jsonPath("$.historico[0].acao").value("REABERTURA"));
    }
}
