package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Saldos no sentido da natureza de cada conta; totais somam só as analíticas. */
public record BalanceteResponse(
        LocalDate inicio,
        LocalDate fim,
        Titularidade titularidade,
        List<LinhaBalancete> linhas,
        BigDecimal totalDebitos,
        BigDecimal totalCreditos,
        boolean equilibrado
) {

    public record LinhaBalancete(
            String codigo,
            String titulo,
            TipoConta tipo,
            int nivel,
            BigDecimal saldoAnterior,
            BigDecimal debitos,
            BigDecimal creditos,
            BigDecimal saldoFinal
    ) {
    }
}
