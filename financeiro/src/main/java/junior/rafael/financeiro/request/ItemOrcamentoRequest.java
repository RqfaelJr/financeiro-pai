package junior.rafael.financeiro.request;

import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;

import java.math.BigDecimal;
import java.util.List;

/**
 * titularidade vazia = a sugerida da conta; grupo vazio = o da conta (classe 3 vira DESPESA_FIXA_SAUDE;
 * GASTO_VARIAVEL só para classe 3). valores: 12 meses, índice 0 = janeiro.
 */
public record ItemOrcamentoRequest(
        int exercicio,
        Long contaId,
        String rubrica,
        String descricao,
        Titularidade titularidade,
        GrupoOrcamentario grupo,
        List<BigDecimal> valores,
        String motivo
) {
}
