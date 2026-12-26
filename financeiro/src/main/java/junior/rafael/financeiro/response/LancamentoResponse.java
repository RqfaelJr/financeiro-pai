package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

public record LancamentoResponse(
        Long id,
        LocalDate data,
        String historico,
        Titularidade titularidade,
        String categoria,
        String idExterno,
        OrigemLancamento origem,
        BigDecimal valor,
        List<PartidaResponse> partidas,
        Long estornoDeId,
        boolean estornado,
        boolean conciliado
) {

    public static LancamentoResponse fromEntity(Lancamento l) {
        return new LancamentoResponse(l.getId(), l.getData(), l.getHistorico(), l.getTitularidade(), l.getCategoria(),
                l.getIdExterno(), l.getOrigem(), l.totalDebitos(),
                l.getPartidas().stream().map(PartidaResponse::fromEntity).toList(),
                l.getEstornoDe() == null ? null : l.getEstornoDe().getId(), !l.getEstornos().isEmpty(),
                l.getConciliadoEm() != null);
    }
}
