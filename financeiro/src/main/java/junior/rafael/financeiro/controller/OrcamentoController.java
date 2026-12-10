package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.request.ItemOrcamentoRequest;
import junior.rafael.financeiro.response.AlteracaoOrcamentariaResponse;
import junior.rafael.financeiro.response.ItemOrcamentoResponse;
import junior.rafael.financeiro.response.OrcamentoResponse;
import junior.rafael.financeiro.service.OrcamentoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/orcamento")
@RequiredArgsConstructor
public class OrcamentoController {

    private final OrcamentoService orcamentoService;

    /** titularidade vazia ou CONSOLIDADO = todos os titulares. */
    @GetMapping
    public OrcamentoResponse grade(@RequestParam int exercicio, @RequestParam(required = false) String titularidade) {
        Titularidade titular = titularidade == null || titularidade.isBlank() || "CONSOLIDADO".equals(titularidade)
                ? null : Titularidade.valueOf(titularidade);
        return orcamentoService.grade(exercicio, titular);
    }

    @PostMapping("/itens")
    public ResponseEntity<ItemOrcamentoResponse> criar(@RequestBody ItemOrcamentoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(orcamentoService.criar(request));
    }

    @PutMapping("/itens/{id}")
    public ItemOrcamentoResponse editar(@PathVariable Long id, @RequestBody ItemOrcamentoRequest request) {
        return orcamentoService.editar(id, request);
    }

    @GetMapping("/alteracoes")
    public List<AlteracaoOrcamentariaResponse> alteracoes(@RequestParam int exercicio) {
        return orcamentoService.alteracoes(exercicio);
    }
}
