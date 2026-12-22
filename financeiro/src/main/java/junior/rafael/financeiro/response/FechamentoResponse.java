package junior.rafael.financeiro.response;

import java.util.List;

/** Resposta do fechamento: o protocolo de auditoria gerado, a situação dos períodos e o backup automático. */
public record FechamentoResponse(String protocolo, List<String> fechados, List<PeriodosResponse.Evento> historico,
                                 BackupResponse backup) {
}
