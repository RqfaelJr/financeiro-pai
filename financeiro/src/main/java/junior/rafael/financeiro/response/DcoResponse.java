package junior.rafael.financeiro.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * DCO — Dashboard de Controle Orçamentário (MGS v1.9, 4.3.2) de um mês: as 4 faixas (KPIs, categorias com semáforo,
 * tendência YTD e DDR) e a tabela compacta dos maiores lançamentos. Percentuais em 0–100 com 1 casa.
 */
public record DcoResponse(String mes, String titularidade, String natureza, BigDecimal ritmoLinear, Kpis kpis,
                          List<Categoria> categorias, List<PontoYtd> ytd, List<Destinacao> ddr,
                          List<LancamentoDco> maioresLancamentos) {

    /**
     * saldoDisponivel = orçado − realizado − comprometido; execucaoDespesa = (realizado + comprometido) ÷ orçado;
     * resultado = receitas − despesas realizadas; disponibilidadeLiquida = caixa livre (DDR) − comprometido.
     */
    public record Kpis(BigDecimal despesaOrcada, BigDecimal despesaRealizada, BigDecimal despesaComprometida,
                       BigDecimal saldoDisponivel, BigDecimal execucaoDespesa, BigDecimal receitaOrcada,
                       BigDecimal receitaRealizada, BigDecimal execucaoReceita, BigDecimal resultado,
                       BigDecimal caixaLivre, BigDecimal disponibilidadeLiquida, int pendencias,
                       BigDecimal valorPendente) {
    }

    /** Despesa orçamentária por conta; semaforo VERMELHO, AMARELO ou VERDE; rotulo para a tela. */
    public record Categoria(String codigoConta, String titulo, String natureza, BigDecimal orcado,
                            BigDecimal realizado, BigDecimal comprometido, BigDecimal execucao, String semaforo,
                            String rotulo) {
    }

    /** Acumulados de janeiro até o mês. */
    public record PontoYtd(String mes, BigDecimal receitaAcumulada, BigDecimal despesaAcumulada,
                           BigDecimal saldoAcumulado) {
    }

    /** Saldos por Destinação de Recursos no fim do mês (ou hoje, no mês corrente); segregado = fora do caixa livre. */
    public record Destinacao(String destinacao, String contas, BigDecimal saldo, boolean segregado) {
    }

    /** tipo: RECEITA, DESPESA ou MOVIMENTACAO; conciliavel = mexe no banco (1.1.1.x) e o mês está aberto. */
    public record LancamentoDco(Long id, LocalDate data, String historico, String codigoConta, String tituloConta,
                                String titularidade, String origem, String tipo, BigDecimal valor, boolean conciliado,
                                boolean conciliavel) {
    }
}
