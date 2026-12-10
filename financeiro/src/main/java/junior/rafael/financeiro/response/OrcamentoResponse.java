package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** Grade do exercício: itens, totais mensais por grupo e resultado (receitas − demais grupos) por mês. */
public record OrcamentoResponse(
        int exercicio,
        List<ItemOrcamentoResponse> itens,
        Map<GrupoOrcamentario, List<BigDecimal>> totais,
        List<BigDecimal> resultado
) {
}
