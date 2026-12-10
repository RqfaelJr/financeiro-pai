package junior.rafael.financeiro.response;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Teto de gastos variáveis da Norma 3 na data: o mês e a semana dela. nivel: VERDE, AMARELO (≥ 80%),
 * VERMELHO (≥ 100%) ou SEM_TETO (nada orçado; percentual nulo).
 */
public record TetoVariavelResponse(LocalDate data, Periodo mes, Periodo semana) {

    public record Periodo(LocalDate inicio, LocalDate fim, BigDecimal teto, BigDecimal consumido, BigDecimal disponivel,
                          BigDecimal percentual, String nivel) {
    }
}
