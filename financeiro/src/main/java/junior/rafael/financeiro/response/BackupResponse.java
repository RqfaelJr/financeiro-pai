package junior.rafael.financeiro.response;

import java.time.LocalDateTime;

/** Resultado de um backup: ok com o arquivo gerado, ou a mensagem do erro (o backup nunca derruba o fechamento). */
public record BackupResponse(boolean ok, Arquivo arquivo, String mensagem) {

    public record Arquivo(String nome, long tamanhoBytes, LocalDateTime criadoEm) {
    }
}
