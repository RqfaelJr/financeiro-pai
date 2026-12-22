package junior.rafael.financeiro.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import junior.rafael.financeiro.configuration.ModoEnsaio;
import junior.rafael.financeiro.response.BackupResponse;
import junior.rafael.financeiro.response.SobreResponse;
import junior.rafael.financeiro.service.BackupService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

/** Selo "Sobre o Sistema" (versões de scf.versoes.* e changelog.json) e backup do banco sob demanda. */
@RestController
@RequestMapping("/api/v1/sistema")
public class SistemaController {

    private final SobreResponse sobre;
    private final BackupService backupService;

    public SistemaController(@Value("${scf.versoes.manual-regras}") String manualRegras,
                             @Value("${scf.versoes.pcasp}") String pcasp,
                             @Value("${scf.versoes.orcamento}") String orcamento,
                             @Value("${scf.versoes.planilha}") String planilha,
                             ModoEnsaio modoEnsaio, ObjectMapper objectMapper, BackupService backupService) {
        this.sobre = new SobreResponse("Sistema Contábil Familiar (SCF)", 2027, manualRegras, pcasp, orcamento, planilha,
                modoEnsaio.ativo(), changelog(objectMapper));
        this.backupService = backupService;
    }

    @GetMapping("/sobre")
    public SobreResponse sobre() {
        return sobre;
    }

    /** Backup rápido antes de mexer em lote; o fechamento mensal faz um automaticamente. */
    @PostMapping("/backup")
    public BackupResponse backup() {
        return backupService.backup("manual");
    }

    @GetMapping("/backups")
    public List<BackupResponse.Arquivo> backups() {
        return backupService.listar();
    }

    private static List<SobreResponse.EntradaChangelog> changelog(ObjectMapper objectMapper) {
        try (InputStream in = new ClassPathResource("changelog.json").getInputStream()) {
            return objectMapper.readValue(in, new TypeReference<>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
