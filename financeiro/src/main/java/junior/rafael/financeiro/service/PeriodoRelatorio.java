package junior.rafael.financeiro.service;

import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.IntStream;

/** Intervalo de um demonstrativo pela periodicidade do Manual (5.4): mês 1–12, trimestre 1–4 ou o ano inteiro. */
public record PeriodoRelatorio(Periodicidade periodicidade, int ano, Integer periodo, LocalDate inicio, LocalDate fim) {

    public static PeriodoRelatorio de(Periodicidade periodicidade, int ano, Integer periodo) {
        return switch (periodicidade) {
            case MES -> {
                exigirPeriodo(periodo, 12, "mês");
                yield new PeriodoRelatorio(periodicidade, ano, periodo, LocalDate.of(ano, periodo, 1),
                        YearMonth.of(ano, periodo).atEndOfMonth());
            }
            case TRIMESTRE -> {
                exigirPeriodo(periodo, 4, "trimestre");
                yield new PeriodoRelatorio(periodicidade, ano, periodo, LocalDate.of(ano, (periodo - 1) * 3 + 1, 1),
                        YearMonth.of(ano, periodo * 3).atEndOfMonth());
            }
            case ANO -> new PeriodoRelatorio(periodicidade, ano, null, LocalDate.of(ano, 1, 1), LocalDate.of(ano, 12, 31));
        };
    }

    /** O período do mesmo tamanho imediatamente antes (janeiro → dezembro do ano anterior). */
    public PeriodoRelatorio anterior() {
        return switch (periodicidade) {
            case MES -> periodo == 1 ? de(periodicidade, ano - 1, 12) : de(periodicidade, ano, periodo - 1);
            case TRIMESTRE -> periodo == 1 ? de(periodicidade, ano - 1, 4) : de(periodicidade, ano, periodo - 1);
            case ANO -> de(periodicidade, ano - 1, null);
        };
    }

    /** Índices (0 = janeiro) dos meses cobertos, para somar a grade do orçamento. */
    public List<Integer> meses() {
        return IntStream.rangeClosed(inicio.getMonthValue() - 1, fim.getMonthValue() - 1).boxed().toList();
    }

    private static void exigirPeriodo(Integer periodo, int maximo, String nome) {
        if (periodo == null || periodo < 1 || periodo > maximo) {
            throw new RegraContabilException("PERIODO_INVALIDO", "Informe o " + nome + " entre 1 e " + maximo);
        }
    }
}
