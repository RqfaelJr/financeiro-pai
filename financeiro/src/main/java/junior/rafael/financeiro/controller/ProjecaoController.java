package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.request.PremissaProjecaoRequest;
import junior.rafael.financeiro.response.PremissaProjecaoResponse;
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
        return projecaoService.premissas(exercicio);
    }

    @PutMapping("/premissas")
    public PremissaProjecaoResponse salvarPremissas(@RequestParam int exercicio, @RequestBody PremissaProjecaoRequest request) {
        return projecaoService.salvarPremissas(exercicio, request);
    }
}
