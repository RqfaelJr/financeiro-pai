package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.request.PremissaProjecaoRequest;
import junior.rafael.financeiro.response.PremissaProjecaoResponse;
import junior.rafael.financeiro.response.ProjecaoTrienalResponse;
import junior.rafael.financeiro.service.ProjecaoTrienalService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/projecao")
@RequiredArgsConstructor
public class ProjecaoController {

    private final ProjecaoTrienalService projecaoService;

    @GetMapping("/premissas")
    public PremissaProjecaoResponse premissas(@RequestParam int exercicio) {
        return projecaoService.premissas(Parametros.exercicio(exercicio));
    }

    @PutMapping("/premissas")
    public PremissaProjecaoResponse salvarPremissas(@RequestParam int exercicio, @RequestBody PremissaProjecaoRequest request) {
        return projecaoService.salvarPremissas(Parametros.exercicio(exercicio), request);
    }

    /** titularidade vazia ou CONSOLIDADO = todos os titulares. */
    @GetMapping("/trienal")
    public ProjecaoTrienalResponse trienal(@RequestParam int exercicio, @RequestParam(required = false) String titularidade) {
        Titularidade titular = Parametros.titularidade(titularidade);
        return projecaoService.projetar(Parametros.exercicio(exercicio), titular);
    }
}
