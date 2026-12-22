package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Balanço Financeiro (MCASP): ingressos × dispêndios de caixa (1.1.1.x), no período e no anterior. */
public record BfResponse(
        String periodicidade,
        int ano,
        Integer periodo,
        LocalDate inicio,
        LocalDate fim,
        LocalDate inicioAnterior,
        LocalDate fimAnterior,
        Titularidade titularidade,
        List<LinhaBf> ingressos,
        LinhaBf totalIngressos,
        List<LinhaBf> dispendios,
        LinhaBf totalDispendios,
        boolean equilibrado,
        Indicadores indicadores
) {

    /** codigoConta: grupo(s) PCASP Familiar somados na linha; vazio em títulos de seção e totais. */
    public record LinhaBf(String referencia, String codigoConta, String titulo, int nivel, BigDecimal atual, BigDecimal anterior) {
    }

    /** Do período atual; razões com 4 casas, nulas quando o denominador é zero. */
    public record Indicadores(BigDecimal variacaoCaixa, BigDecimal comprometimentoRenda, BigDecimal autonomia) {
    }
}
