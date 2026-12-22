package junior.rafael.financeiro.exportacao;

import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.response.BalanceteResponse;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.response.BfResponse;
import junior.rafael.financeiro.response.BoResponse;
import junior.rafael.financeiro.response.DfcResponse;
import junior.rafael.financeiro.response.DreResponse;
import junior.rafael.financeiro.response.PeriodosResponse;
import junior.rafael.financeiro.response.PrevistoRealizadoLinha;
import junior.rafael.financeiro.response.ProjecaoTrienalResponse;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/** Pacote de auditoria do exercício (Manual 5.4, item 6.b), com os selos de validação para a conferência cruzada. */
public record PacoteAuditoria(
        int exercicio,
        Titularidade titularidade,
        LocalDateTime geradoEm,
        LocalDate inicio,
        LocalDate fim,
        List<Validacao> validacoes,
        BalanceteResponse balancete,
        BalancoPatrimonialResponse bp,
        DreResponse dre,
        BoResponse bo,
        BfResponse bf,
        DfcResponse dfc,
        List<LinhaDiario> diario,
        List<PrevistoRealizadoLinha> previstoRealizado,
        ProjecaoTrienalResponse projecaoAfo,
        /** Fechamentos e reaberturas dos meses do exercício, com o protocolo de auditoria de cada fechamento. */
        List<PeriodosResponse.Evento> fechamentos
) {

    public record Validacao(String relatorio, String indicador, boolean ok) {
    }

    /** Uma partida do diário. */
    public record LinhaDiario(Long lancamentoId, LocalDate data, String historico, Titularidade titularidade,
                              OrigemLancamento origem, Long estornoDeId, String codigoConta, String tituloConta,
                              Natureza natureza, BigDecimal valor, Long contratoId) {
    }
}
