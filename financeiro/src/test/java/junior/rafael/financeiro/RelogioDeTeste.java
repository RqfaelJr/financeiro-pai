package junior.rafael.financeiro;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;

/**
 * Relógio dos testes: por padrão em 31/12/2027, depois de todo o exercício de 2027, para a trava de data do
 * fechamento não interferir; o teste da trava move a data e chama {@link #voltarAoPadrao()} no fim.
 */
public class RelogioDeTeste extends Clock {

    private static final ZoneId FUSO = ZoneId.of("America/Sao_Paulo");
    private static final LocalDate PADRAO = LocalDate.of(2027, 12, 31);

    private Instant agora = meioDia(PADRAO);

    public void hoje(LocalDate data) {
        agora = meioDia(data);
    }

    public void voltarAoPadrao() {
        agora = meioDia(PADRAO);
    }

    @Override
    public ZoneId getZone() {
        return FUSO;
    }

    @Override
    public Clock withZone(ZoneId zone) {
        return Clock.fixed(agora, zone);
    }

    @Override
    public Instant instant() {
        return agora;
    }

    private static Instant meioDia(LocalDate data) {
        return data.atTime(12, 0).atZone(FUSO).toInstant();
    }
}
