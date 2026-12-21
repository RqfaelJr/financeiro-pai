package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

/**
 * Um lançamento com as suas partidas, como o BO e o BF o leem: o estorno vale pela origem do estornado e com sinal
 * trocado, de modo que estornar um pagamento de parcela desconta da linha de parcelas.
 */
record LancamentoDoPeriodo(Lancamento lancamento, List<Partida> partidas) {

    static List<LancamentoDoPeriodo> agrupar(List<Partida> partidas) {
        Map<Long, LancamentoDoPeriodo> porLancamento = new LinkedHashMap<>();
        for (Partida p : partidas) {
            porLancamento.computeIfAbsent(p.getLancamento().getId(), id -> new LancamentoDoPeriodo(p.getLancamento(), new ArrayList<>()))
                    .partidas().add(p);
        }
        return List.copyOf(porLancamento.values());
    }

    boolean estorno() {
        return lancamento.getEstornoDe() != null;
    }

    OrigemLancamento origemEfetiva() {
        return estorno() ? lancamento.getEstornoDe().getOrigem() : lancamento.getOrigem();
    }

    /** Abertura e ajustes de contrato (deságio, juros incorporados, reclassificação) não são execução orçamentária. */
    boolean foraDoOrcamento() {
        OrigemLancamento origem = origemEfetiva();
        return origem == OrigemLancamento.ABERTURA || origem == OrigemLancamento.AJUSTE_CONTRATO;
    }

    BigDecimal sinal() {
        return estorno() ? BigDecimal.ONE.negate() : BigDecimal.ONE;
    }

    /** Natureza que a partida tinha no lançamento original (o estorno inverte D e C). */
    Natureza naturezaOriginal(Partida p) {
        if (!estorno()) {
            return p.getNatureza();
        }
        return p.getNatureza() == Natureza.D ? Natureza.C : Natureza.D;
    }

    boolean temConta(String prefixo) {
        return partidas.stream().anyMatch(p -> p.getConta().getCodigo().startsWith(prefixo));
    }

    /** Total pago num pagamento de parcela (juros + amortização), com o sinal do estorno. */
    BigDecimal totalDebitos() {
        return partidas.stream().filter(p -> p.getNatureza() == Natureza.D).map(Partida::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    ContratoPassivo contrato() {
        Stream<Partida> candidatas = estorno()
                ? Stream.concat(partidas.stream(), lancamento.getEstornoDe().getPartidas().stream())
                : partidas.stream();
        return candidatas.map(Partida::getContrato).filter(Objects::nonNull).findFirst().orElse(null);
    }

    /**
     * Divide um pagamento de parcela (positivo; negativo no estorno) em [até a parcela do contrato, excedente]. O
     * excedente é amortização extraordinária (Avalanche).
     */
    static BigDecimal[] dividirParcela(BigDecimal pago, ContratoPassivo contrato) {
        BigDecimal parcela = contrato == null || contrato.getValorParcela() == null
                ? pago.abs() : contrato.getValorParcela();
        BigDecimal normal = pago.abs().min(parcela);
        if (pago.signum() < 0) {
            normal = normal.negate();
        }
        return new BigDecimal[]{normal, pago.subtract(normal)};
    }
}
