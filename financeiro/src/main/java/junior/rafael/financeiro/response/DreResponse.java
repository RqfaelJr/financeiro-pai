package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * DRE (VPA − VPD) do período, com o acumulado no ano até o fim dele. Linhas com numeração hierárquica:
 * "1" receitas / "2" despesas (nível 1), "1.1" grupo (nível 2, ex.: 4.1), "1.1.1" conta analítica (nível 3).
 */
public record DreResponse(
        String periodicidade,
        int ano,
        Integer periodo,
        LocalDate inicio,
        LocalDate fim,
        Titularidade titularidade,
        List<LinhaDre> linhas,
        BigDecimal totalReceitas,
        BigDecimal totalDespesas,
        BigDecimal resultado,
        BigDecimal totalReceitasAcumulado,
        BigDecimal totalDespesasAcumulado,
        BigDecimal resultadoAcumulado
) {

    public record LinhaDre(String referencia, String codigoConta, String titulo, int nivel, BigDecimal valor,
                           BigDecimal acumulado) {
    }
}
