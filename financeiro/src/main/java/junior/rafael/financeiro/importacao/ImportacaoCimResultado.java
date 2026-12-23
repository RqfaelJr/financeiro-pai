package junior.rafael.financeiro.importacao;

import java.math.BigDecimal;
import java.util.List;

/**
 * Resultado (ou prévia, com simulacao) da importação do CIM, mês a mês. situacao: NOVO, RETIFICADO (versão nova) ou
 * SEM_ALTERACAO; lancamento: o que aconteceu com o PIX no SCF.
 */
public record ImportacaoCimResultado(boolean simulacao, List<MesCim> meses) {

    public record MesCim(String mes, int versao, String situacao, BigDecimal pixEfetivamenteTransferido,
                         BigDecimal repassePrevisto, BigDecimal pixNoBanco, String lancamento,
                         List<Conferencia> conferencias) {
    }

    /** codigo: PIX_X_BANCO (a), REPASSE_X_PIX (b) ou CONTINUIDADE (c). */
    public record Conferencia(String codigo, boolean ok, String mensagem) {
    }
}
