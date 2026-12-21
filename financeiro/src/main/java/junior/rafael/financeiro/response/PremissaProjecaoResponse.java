package junior.rafael.financeiro.response;

import java.math.BigDecimal;

/** {@code gravada} = falso quando valem os padrões da planilha (4,5%, 4,5% e R$ 0,00). */
public record PremissaProjecaoResponse(int exercicio, BigDecimal taxaReceitas, BigDecimal taxaDespesas,
                                       BigDecimal amortizacaoExtraAnual, boolean gravada) {
}
