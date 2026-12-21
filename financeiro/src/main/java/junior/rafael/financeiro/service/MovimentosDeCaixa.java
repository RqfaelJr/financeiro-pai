package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.repository.PartidaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;

/**
 * Movimentos do caixa (1.1.1.x) de um período, como o BF e a DFC os leem (Manual 5.4): o efeito de cada lançamento no
 * caixa é rateado entre as partidas do outro lado que não são caixa, e cada relatório classifica as mesmas partes.
 */
@Component
@RequiredArgsConstructor
class MovimentosDeCaixa {

    static final String CAIXA = "1.1.1.";

    private final PartidaRepository partidaRepository;

    /** Um lançamento que mexe no caixa; {@code efeito} = débitos − créditos em 1.1.1.x (nunca zero). */
    record Movimento(LancamentoDoPeriodo lancamento, BigDecimal efeito, List<Parte> partes) {
    }

    /**
     * Parte do efeito atribuída a uma contrapartida (nula quando não há partida não-caixa do outro lado). O valor tem
     * o sinal do caixa (+ entrada, − saída) e as partes somam o efeito; {@code entradaOriginal} é o sentido do
     * lançamento original (o estorno usa o do estornado).
     */
    record Parte(Partida contrapartida, BigDecimal valor, boolean entradaOriginal) {
    }

    /** Lançamentos do período que mexem no caixa, sem a abertura (que já está no saldo inicial). */
    List<Movimento> doPeriodo(PeriodoRelatorio p, List<Titularidade> titulares) {
        List<Movimento> movimentos = new ArrayList<>();
        for (LancamentoDoPeriodo l : LancamentoDoPeriodo.agrupar(partidaRepository.doPeriodo(p.inicio(), p.fim(), titulares))) {
            if (l.origemEfetiva() == OrigemLancamento.ABERTURA && !l.estorno()) {
                continue;
            }
            BigDecimal efeito = BigDecimal.ZERO;
            for (Partida partida : l.partidas()) {
                if (partida.getConta().getCodigo().startsWith(CAIXA)) {
                    efeito = efeito.add(partida.getNatureza() == Natureza.D ? partida.getValor() : partida.getValor().negate());
                }
            }
            if (efeito.signum() == 0) {
                continue; // não mexe no caixa ou é transferência entre contas do caixa
            }
            movimentos.add(new Movimento(l, efeito, ratear(l, efeito)));
        }
        return movimentos;
    }

    /** Saldo de 1.1.1.x no início do período, com a abertura. */
    BigDecimal saldoInicial(PeriodoRelatorio p, List<Titularidade> titulares) {
        return partidaRepository.caixaNoInicio(p.inicio(), p.fim(), titulares, OrigemLancamento.ABERTURA, Natureza.D);
    }

    /** Saldo de 1.1.1.x no fim do período pela soma das partidas (não pelo fluxo), para conferir o rateio. */
    BigDecimal saldoFinal(PeriodoRelatorio p, List<Titularidade> titulares) {
        return partidaRepository.caixaAte(p.fim(), titulares, Natureza.D);
    }

    /** Proporção dos valores das contrapartidas; o resto do arredondamento vai para a última. */
    private static List<Parte> ratear(LancamentoDoPeriodo l, BigDecimal efeito) {
        boolean entrada = efeito.signum() > 0;
        boolean entradaOriginal = l.estorno() != entrada;
        Natureza outroLado = entrada ? Natureza.C : Natureza.D;
        List<Partida> contrapartidas = l.partidas().stream()
                .filter(p -> p.getNatureza() == outroLado && !p.getConta().getCodigo().startsWith(CAIXA))
                .toList();
        if (contrapartidas.isEmpty()) {
            return List.of(new Parte(null, efeito, entradaOriginal));
        }
        BigDecimal total = efeito.abs();
        BigDecimal base = contrapartidas.stream().map(Partida::getValor).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal restante = total;
        List<Parte> partes = new ArrayList<>();
        for (int i = 0; i < contrapartidas.size(); i++) {
            Partida p = contrapartidas.get(i);
            BigDecimal parte = i == contrapartidas.size() - 1 ? restante
                    : total.multiply(p.getValor()).divide(base, 2, RoundingMode.HALF_EVEN);
            restante = restante.subtract(parte);
            partes.add(new Parte(p, entrada ? parte : parte.negate(), entradaOriginal));
        }
        return partes;
    }
}
