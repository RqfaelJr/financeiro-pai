package junior.rafael.financeiro.response;

import java.math.BigDecimal;
import java.util.List;

/**
 * Etapa 1 do Modal de Fechamento: bloqueios (impedem o fechamento quando não ok), alertas (só avisam) e o resumo do mês
 * para a conciliação da etapa 2. Valores consolidados (os três titulares).
 */
public record PreValidacaoFechamentoResponse(String mes, boolean podeFechar, List<Verificacao> bloqueios,
                                             List<Verificacao> alertas, Resumo resumo) {

    public record Verificacao(String codigo, String descricao, boolean ok, String detalhe) {
    }

    /** saldoBanco: 1.1.1.01 no último dia do mês; parcelas: realizado da linha 4.1 do BO (parcela cheia). */
    public record Resumo(BigDecimal saldoBanco, BigDecimal saldoTransitoria, BigDecimal receitas, BigDecimal despesas,
                         BigDecimal resultado, BigDecimal parcelas, BigDecimal tetoVariavel,
                         BigDecimal consumidoVariavel) {
    }
}
