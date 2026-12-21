package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exportacao.PacoteAuditoria;
import junior.rafael.financeiro.exportacao.PacoteAuditoriaService;
import junior.rafael.financeiro.exportacao.TabelaCsv;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.nio.charset.StandardCharsets;

/** Exportação de conferência e auditoria (Manual 5.4, item 6.b). titularidade vazia ou CONSOLIDADO = todos. */
@RestController
@RequestMapping("/api/v1/exportacao")
@RequiredArgsConstructor
public class ExportacaoController {

    private final PacoteAuditoriaService pacoteService;

    /** download=true devolve o JSON como anexo (pacote-auditoria-AAAA.json). */
    @GetMapping("/pacote-auditoria")
    public ResponseEntity<PacoteAuditoria> pacote(@RequestParam int exercicio, @RequestParam(required = false) String titularidade,
                                                  @RequestParam(defaultValue = "false") boolean download) {
        PacoteAuditoria pacote = pacoteService.pacote(Parametros.exercicio(exercicio), titular(titularidade));
        ResponseEntity.BodyBuilder resposta = ResponseEntity.ok().contentType(MediaType.APPLICATION_JSON);
        if (download) {
            resposta.header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"pacote-auditoria-" + exercicio + ".json\"");
        }
        return resposta.body(pacote);
    }

    /** Um CSV do pacote: validacoes, balancete, bp, dre, bo, bf, dfc, diario, previsto-realizado ou projecao-afo. */
    @GetMapping("/pacote-auditoria/{arquivo}.csv")
    public ResponseEntity<byte[]> csv(@PathVariable String arquivo, @RequestParam int exercicio,
                                      @RequestParam(required = false) String titularidade) {
        TabelaCsv tabela = pacoteService.tabela(arquivo, Parametros.exercicio(exercicio), titular(titularidade))
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Arquivo desconhecido: " + arquivo));
        return anexo(tabela.csv().getBytes(StandardCharsets.UTF_8), new MediaType("text", "csv", StandardCharsets.UTF_8),
                arquivo + "-" + exercicio + ".csv");
    }

    /** Os 10 CSVs num ZIP. */
    @GetMapping("/pacote-auditoria.zip")
    public ResponseEntity<byte[]> zip(@RequestParam int exercicio, @RequestParam(required = false) String titularidade) {
        byte[] zip = pacoteService.zip(pacoteService.tabelas(pacoteService.pacote(Parametros.exercicio(exercicio), titular(titularidade))));
        return anexo(zip, MediaType.parseMediaType("application/zip"), "pacote-auditoria-" + exercicio + ".zip");
    }

    private static ResponseEntity<byte[]> anexo(byte[] conteudo, MediaType tipo, String arquivo) {
        return ResponseEntity.ok()
                .contentType(tipo)
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + arquivo + "\"")
                .body(conteudo);
    }

    private static Titularidade titular(String titularidade) {
        return Parametros.titularidade(titularidade);
    }
}
