package junior.rafael.financeiro.request;

import java.math.BigDecimal;

/** Taxas em fração (0,045 = 4,5%); amortização extraordinária anual em reais. */
public record PremissaProjecaoRequest(BigDecimal taxaReceitas, BigDecimal taxaDespesas, BigDecimal amortizacaoExtraAnual) {
}
