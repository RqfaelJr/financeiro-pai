package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.util.List;

/** Projeção trienal AFO (aba 7, quadros 2 e 3): valores de T, T+1 e T+2 e o acumulado dos três. */
public record ProjecaoTrienalResponse(
        int exercicio,
        Titularidade titularidade,
        PremissaProjecaoResponse premissas,
        List<Integer> anos,
        List<LinhaProjecao> receitas,
        LinhaProjecao totalReceitas,
        List<LinhaProjecao> despesas,
        LinhaProjecao totalDespesas,
        List<LinhaProjecao> parcelas,
        LinhaProjecao totalParcelas,
        LinhaProjecao amortizacaoExtra,
        LinhaProjecao totalSaidas,
        LinhaProjecao resultado,
        LinhaProjecao necessidadeMensal,
        LinhaProjecao comprometimento,
        String diagnostico
) {

    /** {@code valores} tem 3 posições (T, T+1, T+2); no comprometimento são razões com 4 casas, nulas sem receita. */
    public record LinhaProjecao(String codigoConta, String rubrica, Titularidade titularidade, List<BigDecimal> valores,
                                BigDecimal acumulado) {
    }
}
