package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Balanço Orçamentário (MCASP): Quadro I receitas, Quadro II despesas e Quadro III indicadores. */
public record BoResponse(
        String periodicidade,
        int ano,
        Integer periodo,
        LocalDate inicio,
        LocalDate fim,
        Titularidade titularidade,
        List<LinhaReceita> receitas,
        LinhaReceita totalReceitas,
        LinhaReceita deficit,
        LinhaReceita totalGeralReceitas,
        List<LinhaDespesa> despesas,
        LinhaDespesa totalDespesas,
        LinhaDespesa superavit,
        LinhaDespesa totalGeralDespesas,
        boolean balanceado,
        Indicadores indicadores
) {

    /** codigoConta: grupo(s) PCASP Familiar somados na linha; vazio em títulos de seção e totais. */
    public interface Linha {
        String referencia();
    }

    /** saldo = previsão atualizada − realizada (saldo a realizar). */
    public record LinhaReceita(String referencia, String codigoConta, String titulo, int nivel, BigDecimal previsaoInicial,
                               BigDecimal previsaoAtualizada, BigDecimal realizada, BigDecimal saldo) implements Linha {
    }

    /** Empenhada, liquidada e paga repetem o realizado (data única de competência); saldo = dotação atualizada − paga. */
    public record LinhaDespesa(String referencia, String codigoConta, String titulo, int nivel, BigDecimal dotacaoInicial,
                               BigDecimal dotacaoAtualizada, BigDecimal empenhada, BigDecimal liquidada, BigDecimal paga,
                               BigDecimal saldo) implements Linha {
    }

    /** Razões com 4 casas; nulas quando o denominador é zero. */
    public record Indicadores(BigDecimal resultadoCorrente, BigDecimal resultadoPeriodo, BigDecimal rigidez,
                              BigDecimal execucaoReceita, BigDecimal execucaoDespesa) {
    }
}
