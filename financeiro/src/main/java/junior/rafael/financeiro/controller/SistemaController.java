package junior.rafael.financeiro.controller;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import junior.rafael.financeiro.configuration.ModoEnsaio;
import junior.rafael.financeiro.response.BackupResponse;
import junior.rafael.financeiro.response.SobreResponse;
import junior.rafael.financeiro.service.BackupService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.boot.info.BuildProperties;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

/** "Sobre o Sistema" (sistema.* do application.properties, build-info e changelog.json) e backup sob demanda. */
@RestController
@RequestMapping("/api/v1/sistema")
public class SistemaController {

    private final SobreResponse sobre;
    private final BackupService backupService;

    public SistemaController(Environment env, ObjectProvider<BuildProperties> build, ModoEnsaio modoEnsaio,
                             ObjectMapper objectMapper, BackupService backupService) {
        BuildProperties b = build.getIfAvailable();
        this.sobre = new SobreResponse(env.getRequiredProperty("sistema.nome"), env.getRequiredProperty("sistema.versao"),
                b == null ? null : b.getTime(), env.getRequiredProperty("sistema.exercicio", Integer.class),
                env.getRequiredProperty("sistema.ambiente"),
                new SobreResponse.Compatibilidade(env.getRequiredProperty("sistema.compatibilidade.manual-regras"),
                        env.getRequiredProperty("sistema.compatibilidade.pcasp"),
                        env.getRequiredProperty("sistema.compatibilidade.orcamento"),
                        env.getRequiredProperty("sistema.compatibilidade.planilha")),
                List.of(new SobreResponse.Credito("Concepção, Arquitetura Contábil (MCASP/AFO) e Governança",
                                env.getRequiredProperty("sistema.creditos.concepcao")),
                        new SobreResponse.Credito("Desenvolvimento e Engenharia de Software Java/Spring Boot",
                                env.getRequiredProperty("sistema.creditos.desenvolvimento")),
                        new SobreResponse.Credito("Gestão Colaborativa e Controle Auxiliar",
                                env.getRequiredProperty("sistema.creditos.gestao"))),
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
