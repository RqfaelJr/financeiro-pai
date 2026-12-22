package junior.rafael.financeiro.response;

import java.util.List;

/** Resposta do fechamento: o protocolo de auditoria gerado e a situação dos períodos depois dele. */
public record FechamentoResponse(String protocolo, List<String> fechados, List<PeriodosResponse.Evento> historico) {
}
