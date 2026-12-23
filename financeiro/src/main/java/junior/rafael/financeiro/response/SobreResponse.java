package junior.rafael.financeiro.response;

import java.time.Instant;
import java.util.List;

/**
 * "Sobre o Sistema" (MGS v1.9, 4.3.1): identificação e versão, compatibilidade documental (MGS, PCF, POA e PCS),
 * créditos da equipe, modo ensaio (trava de data do fechamento desligada) e changelog do mais recente.
 */
public record SobreResponse(String nome, String versao, Instant dataBuild, int exercicio, String ambiente,
                            Compatibilidade compatibilidade, List<Credito> creditos, boolean modoEnsaio,
                            List<EntradaChangelog> changelog) {

    public record Compatibilidade(String manualRegras, String pcasp, String orcamento, String planilha) {
    }

    public record Credito(String papel, String nome) {
    }

    public record EntradaChangelog(String versao, String data, String titulo, List<String> itens) {
    }
}
