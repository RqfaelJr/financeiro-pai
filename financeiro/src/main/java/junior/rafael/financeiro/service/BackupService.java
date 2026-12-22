package junior.rafael.financeiro.service;

import junior.rafael.financeiro.response.BackupResponse;
import junior.rafael.financeiro.response.BackupResponse.Arquivo;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

/**
 * Backup do banco com pg_dump (formato custom, restaurável com pg_restore) na pasta scf.backup.dir — no Docker,
 * ./backups do projeto, fora do Git. Roda a cada fechamento mensal e sob demanda; falha vira mensagem, nunca exceção.
 */
@Service
public class BackupService {

    private static final DateTimeFormatter CARIMBO = DateTimeFormatter.ofPattern("yyyyMMdd-HHmmss");

    private final Path pasta;
    private final String url;
    private final String usuario;
    private final String senha;
    private final Clock relogio;

    public BackupService(@Value("${scf.backup.dir:backups}") String pasta,
                         @Value("${spring.datasource.url}") String url,
                         @Value("${spring.datasource.username}") String usuario,
                         @Value("${spring.datasource.password}") String senha,
                         Clock relogio) {
        this.pasta = Path.of(pasta);
        this.url = url;
        this.usuario = usuario;
        this.senha = senha;
        this.relogio = relogio;
    }

    /** motivo entra no nome do arquivo (ex.: "manual", "fechamento-SCF-2027-01-AB12CD"). */
    public BackupResponse backup(String motivo) {
        String nome = "scf-" + LocalDateTime.now(relogio).format(CARIMBO) + "-"
                + motivo.replaceAll("[^A-Za-z0-9-]", "") + ".dump";
        Path destino = pasta.resolve(nome);
        try {
            Files.createDirectories(pasta);
            // jdbc:postgresql://host:porta/banco → host, porta e banco para o pg_dump
            URI uri = URI.create(url.substring("jdbc:".length()));
            ProcessBuilder pb = new ProcessBuilder("pg_dump", "-Fc", "-h", uri.getHost(),
                    "-p", String.valueOf(uri.getPort() == -1 ? 5432 : uri.getPort()), "-U", usuario,
                    "-d", uri.getPath().substring(1), "-f", destino.toString())
                    .redirectErrorStream(true);
            pb.environment().put("PGPASSWORD", senha);
            Process processo = pb.start();
            String saida = new String(processo.getInputStream().readAllBytes(), StandardCharsets.UTF_8).trim();
            if (!processo.waitFor(5, TimeUnit.MINUTES) || processo.exitValue() != 0) {
                Files.deleteIfExists(destino);
                return new BackupResponse(false, null, "pg_dump falhou: " + saida);
            }
            return new BackupResponse(true, arquivo(destino), null);
        } catch (IOException e) {
            return new BackupResponse(false, null, "Backup indisponível (pg_dump não encontrado?): " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return new BackupResponse(false, null, "Backup interrompido");
        }
    }

    /** Backups da pasta, do mais recente. */
    public List<Arquivo> listar() {
        if (!Files.isDirectory(pasta)) {
            return List.of();
        }
        try (Stream<Path> arquivos = Files.list(pasta)) {
            return arquivos.filter(p -> p.getFileName().toString().endsWith(".dump"))
                    .map(this::arquivo)
                    .sorted(Comparator.comparing(Arquivo::criadoEm).reversed())
                    .toList();
        } catch (IOException e) {
            return List.of();
        }
    }

    private Arquivo arquivo(Path p) {
        try {
            return new Arquivo(p.getFileName().toString(), Files.size(p),
                    LocalDateTime.ofInstant(Files.getLastModifiedTime(p).toInstant(), ZoneId.of("America/Sao_Paulo")));
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
