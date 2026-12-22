package junior.rafael.financeiro.response;

import junior.rafael.financeiro.domain.lancamento.Titularidade;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Demonstração dos Fluxos de Caixa (MCASP / NBC TSP 11): caixa (1.1.1.x) por atividade, conciliado com o BF. */
public record DfcResponse(
        String periodicidade,
        int ano,
        Integer periodo,
        LocalDate inicio,
        LocalDate fim,
        LocalDate inicioAnterior,
        LocalDate fimAnterior,
        Titularidade titularidade,
        List<LinhaDfc> operacionais,
        List<LinhaDfc> investimento,
        List<LinhaDfc> financiamento,
        List<LinhaDfc> outros,
        List<LinhaDfc> conciliacao,
        boolean conciliado,
        Indicadores indicadores
) {

    /** codigoConta: grupo(s) PCASP Familiar somados na linha; vazio em títulos de seção, totais e conciliação. */
    public record LinhaDfc(String referencia, String codigoConta, String titulo, int nivel, BigDecimal atual, BigDecimal anterior) {
    }

    /** Do período atual; razões com 4 casas, nulas quando o denominador é zero. */
    public record Indicadores(BigDecimal geracaoOperacional, BigDecimal margemOperacional, BigDecimal coberturaDivida,
                              BigDecimal consumoFinanciamento) {
    }
}
