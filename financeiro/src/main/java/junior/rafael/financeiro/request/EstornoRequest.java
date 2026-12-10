package junior.rafael.financeiro.request;

import java.time.LocalDate;

/** data: dia do estorno, num mês aberto; motivo vai para o histórico do lançamento de estorno. */
public record EstornoRequest(LocalDate data, String motivo) {
}
