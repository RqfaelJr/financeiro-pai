package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exportacao.PacoteAuditoria;
import junior.rafael.financeiro.exportacao.PacoteAuditoriaService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

/** Exportação de conferência e auditoria (Manual 5.4, item 6.b). titularidade vazia ou CONSOLIDADO = todos. */
@RestController
@RequestMapping("/api/v1/exportacao")
@RequiredArgsConstructor
public class ExportacaoController {

    private final PacoteAuditoriaService pacoteService;

    @GetMapping("/pacote-auditoria")
    public PacoteAuditoria pacote(@RequestParam int exercicio, @RequestParam(required = false) String titularidade) {
        return pacoteService.pacote(exercicio, titular(titularidade));
    }

    private static Titularidade titular(String titularidade) {
        return titularidade == null || titularidade.isBlank() || "CONSOLIDADO".equals(titularidade)
                ? null : Titularidade.valueOf(titularidade);
    }
}
