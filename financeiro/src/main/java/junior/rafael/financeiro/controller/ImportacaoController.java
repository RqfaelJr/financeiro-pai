package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.importacao.ImportacaoResultado;
import junior.rafael.financeiro.importacao.ImportacaoService;
import junior.rafael.financeiro.importacao.PacoteCargaInicial;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/importacao")
@RequiredArgsConstructor
public class ImportacaoController {

    private final ImportacaoService importacaoService;

    /** Com simular=true devolve a prévia (contratos com a conta sugerida) sem gravar nada. */
    @PostMapping("/pacote-carga-inicial")
    public ImportacaoResultado importarCargaInicial(@RequestBody PacoteCargaInicial pacote,
                                                    @RequestParam(defaultValue = "false") boolean simular) {
        return importacaoService.importar(pacote, simular);
    }
}
