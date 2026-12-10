package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record RazaoResponse(
        String codigo,
        String titulo,
        LocalDate inicio,
        LocalDate fim,
        Titularidade titularidade,
        BigDecimal saldoInicial,
        List<LinhaRazao> linhas,
        BigDecimal saldoFinal
) {

    public record LinhaRazao(
            LocalDate data,
            Long lancamentoId,
            String historico,
            Titularidade titularidade,
            String contrapartida,
            Natureza natureza,
            BigDecimal valor,
            BigDecimal saldo
    ) {
    }
}
