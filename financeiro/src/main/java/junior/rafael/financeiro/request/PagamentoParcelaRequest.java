package junior.rafael.financeiro.request;

import java.math.BigDecimal;
import java.time.LocalDate;

/** juros e amortizacao são opcionais: quando ausentes, o sistema calcula (juros = saldo × taxa). */
public record PagamentoParcelaRequest(LocalDate data, Long contaPagamentoId, BigDecimal juros, BigDecimal amortizacao) {
}
