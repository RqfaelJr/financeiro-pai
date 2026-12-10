package junior.rafael.financeiro.importacao;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * Pacote "PACOTE_CARGA_INICIAL" exportado pelo protótipo (buildPacoteCargaInicialJSON).
 * Campos que o sistema não usa (orçamento agregado, projeção AFO, dataCaixa, tipo, dentroDoPlano) são ignorados.
 */
public record PacoteCargaInicial(
        Metadata metadata,
        List<ContaImportada> planoContas,
        List<ContratoImportado> inventarioPassivos,
        List<LancamentoImportado> lancamentosIniciais
) {

    public PacoteCargaInicial comContratos(List<ContratoImportado> contratos) {
        return new PacoteCargaInicial(metadata, planoContas, contratos, lancamentosIniciais);
    }

    public PacoteCargaInicial comLancamentos(List<LancamentoImportado> lancamentos) {
        return new PacoteCargaInicial(metadata, planoContas, inventarioPassivos, lancamentos);
    }

    public record Metadata(Integer exercicio, LocalDate dataBase) {
    }

    public record ContaImportada(
            String codigo,
            String titulo,
            String titularidade,
            String classificacaoDfc,
            String regime,
            BigDecimal saldoInicial,
            Boolean gastoVariavel
    ) {

        public ContaImportada(String codigo, String titulo, String titularidade, String classificacaoDfc, String regime,
                              BigDecimal saldoInicial) {
            this(codigo, titulo, titularidade, classificacaoDfc, regime, saldoInicial, null);
        }
    }

    /**
     * codigoConta não vem do protótipo: é preenchido na revisão da prévia. formaDebito é a coluna "Forma de Débito"
     * da planilha (ex.: "Folha de Pagamento", "Conta Corrente").
     */
    public record ContratoImportado(
            String id,
            String credor,
            String contrato,
            String titularidade,
            BigDecimal saldoDevedor,
            BigDecimal valorParcela,
            Integer parcelasAVencer,
            BigDecimal taxaJurosMensalPct,
            String inicioCarencia,
            String status,
            String codigoConta,
            String formaDebito
    ) {

        public ContratoImportado comSaldo(BigDecimal saldo) {
            return new ContratoImportado(id, credor, contrato, titularidade, saldo, valorParcela, parcelasAVencer,
                    taxaJurosMensalPct, inicioCarencia, status, codigoConta, formaDebito);
        }

        public ContratoImportado comConta(String conta) {
            return new ContratoImportado(id, credor, contrato, titularidade, saldoDevedor, valorParcela, parcelasAVencer,
                    taxaJurosMensalPct, inicioCarencia, status, conta, formaDebito);
        }
    }

    public record LancamentoImportado(
            String idExterno,
            LocalDate dataCompetencia,
            String titularidade,
            String categoria,
            String contaDebito,
            String contaCredito,
            String descricao,
            BigDecimal valor
    ) {
    }
}
