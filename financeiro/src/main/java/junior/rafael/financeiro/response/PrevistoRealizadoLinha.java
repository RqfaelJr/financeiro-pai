package junior.rafael.financeiro.response;

import java.math.BigDecimal;

/** Previsto × realizado de uma conta num mês (1–12); desvio = realizado − previsto. */
public record PrevistoRealizadoLinha(String codigoConta, String tituloConta, int mes, BigDecimal previsto,
                                     BigDecimal realizado, BigDecimal desvio) {
}
