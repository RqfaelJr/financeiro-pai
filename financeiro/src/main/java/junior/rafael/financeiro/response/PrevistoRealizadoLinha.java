package junior.rafael.financeiro.response;

import java.math.BigDecimal;

/**
 * Previsto × realizado de uma conta num mês (1–12); desvio = realizado − previsto. Captação (crédito em passivo com
 * caixa) e resgate (crédito em 1.2 com caixa) ficam em entradaCapital, fora do realizado e do desvio; a coluna vem por
 * último para não deslocar as anteriores no CSV.
 */
public record PrevistoRealizadoLinha(String codigoConta, String tituloConta, int mes, BigDecimal previsto,
                                     BigDecimal realizado, BigDecimal desvio, BigDecimal entradaCapital) {
}
