package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.periodo.HistoricoPeriodo;

import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;

/** fechados: meses fechados ("2027-01"), em ordem; historico: fechamentos e reaberturas, do mais recente. */
public record PeriodosResponse(List<String> fechados, List<Evento> historico) {

    public record Evento(String competencia, String acao, String justificativa, LocalDateTime registradoEm) {

        public static Evento of(HistoricoPeriodo h) {
            return new Evento(YearMonth.from(h.getCompetencia()).toString(), h.getAcao().name(), h.getJustificativa(),
                    h.getRegistradoEm());
        }
    }
}
