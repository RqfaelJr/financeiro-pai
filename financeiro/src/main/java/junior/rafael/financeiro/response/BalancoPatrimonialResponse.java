package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record BalancoPatrimonialResponse(
        LocalDate data,
        Titularidade titularidade,
        List<LinhaBalanco> ativo,
        List<LinhaBalanco> passivoCirculante,
        List<LinhaBalanco> passivoNaoCirculante,
        List<LinhaBalanco> patrimonioLiquido,
        BigDecimal resultadoExerciciosAnteriores,
        BigDecimal resultadoExercicio,
        BigDecimal totalAtivo,
        BigDecimal totalPassivoCirculante,
        BigDecimal totalPassivoNaoCirculante,
        BigDecimal totalPassivo,
        BigDecimal totalPatrimonioLiquido,
        BigDecimal totalPassivoEPatrimonioLiquido,
        boolean equilibrado
) {

    public record LinhaBalanco(String codigo, String titulo, TipoConta tipo, int nivel, BigDecimal valor) {
    }
}
