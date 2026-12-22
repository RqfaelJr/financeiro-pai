package junior.rafael.financeiro.response;

/**
 * Versões compatíveis vigentes dos documentos de referência: manual de regras (MGS), plano de contas PCASP Familiar
 * (PCF), orçamento (POA) e planilha Painel de Controle.
 */
public record SobreResponse(String sistema, int exercicioBase, String manualRegras, String pcasp, String orcamento,
                            String planilha) {
}
