package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.domain.orcamento.ItemOrcamento;

import java.math.BigDecimal;
import java.util.List;

/** id nulo e contratoId preenchido = parcela de dívida derivada do contrato. */
public record ItemOrcamentoResponse(
        Long id,
        Long contaId,
        String codigoConta,
        String tituloConta,
        String rubrica,
        String descricao,
        Titularidade titularidade,
        GrupoOrcamentario grupo,
        List<BigDecimal> valores,
        BigDecimal total,
        Long contratoId
) {

    public static ItemOrcamentoResponse of(ItemOrcamento i) {
        return new ItemOrcamentoResponse(i.getId(), i.getConta().getId(), i.getConta().getCodigo(), i.getConta().getTitulo(),
                i.getRubrica(), i.getDescricao(), i.getTitularidade(), i.getGrupo(), List.copyOf(i.getValores()), i.total(), null);
    }
}
