package junior.rafael.financeiro.response;

import java.util.List;

/**
 * Versões compatíveis vigentes dos documentos de referência: manual de regras (MGS), plano de contas PCASP Familiar
 * (PCF), orçamento (POA) e planilha Painel de Controle (PCS); modoEnsaio avisa que a trava de data do fechamento está
 * desligada; changelog do mais recente para o mais antigo.
 */
public record SobreResponse(String sistema, int exercicioBase, String manualRegras, String pcasp, String orcamento,
                            String planilha, boolean modoEnsaio, List<EntradaChangelog> changelog) {

    public record EntradaChangelog(String data, String titulo, List<String> itens) {
    }
}
