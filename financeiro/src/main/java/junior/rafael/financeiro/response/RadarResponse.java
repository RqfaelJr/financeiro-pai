package junior.rafael.financeiro.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Radar M/M+1/M+2 (Manual 5.4, item 2): caixa livre projetado. semaforo: VERMELHO (saldo final negativo), AMARELO
 * (abaixo do colchão de um mês de parcelas) ou VERDE. Corte sugerido = |déficit| ÷ 3; receita ideal = receita
 * média prevista + corte. atrasados: saldo dos contratos ATRASADO_ACORDO, fora da projeção.
 */
public record RadarResponse(
        LocalDate data,
        BigDecimal saldoInicial,
        List<MesRadar> meses,
        BigDecimal saldoFinal,
        BigDecimal colchao,
        String semaforo,
        BigDecimal deficitTrimestral,
        BigDecimal corteMensalSugerido,
        BigDecimal receitaPrevistaMedia,
        BigDecimal receitaIdeal,
        BigDecimal atrasados,
        List<String> avisos
) {

    /** base: MAIOR_ENTRE_PREVISTO_E_REALIZADO (mês M) ou PREVISTO. despesas = fixas, aportes e variáveis. */
    public record MesRadar(String mes, String base, BigDecimal receitas, BigDecimal despesas, BigDecimal parcelas,
                           BigDecimal fluxo, BigDecimal saldoFinal) {
    }
}
