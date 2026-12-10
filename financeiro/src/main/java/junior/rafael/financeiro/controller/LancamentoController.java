package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.request.EstornoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.response.LancamentoResponse;
import junior.rafael.financeiro.service.LancamentoService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/lancamentos")
@RequiredArgsConstructor
public class LancamentoController {

    private final LancamentoService lancamentoService;

    @GetMapping
    @Transactional(readOnly = true)
    public List<LancamentoResponse> listar() {
        return lancamentoService.listar().stream().map(LancamentoResponse::fromEntity).toList();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<LancamentoResponse> criar(@RequestBody LancamentoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(LancamentoResponse.fromEntity(lancamentoService.criar(request)));
    }

    @PutMapping("/{id}")
    @Transactional
    public LancamentoResponse editar(@PathVariable Long id, @RequestBody LancamentoRequest request) {
        return LancamentoResponse.fromEntity(lancamentoService.editar(id, request));
    }

    @PostMapping("/{id}/estorno")
    @Transactional
    public ResponseEntity<LancamentoResponse> estornar(@PathVariable Long id, @RequestBody EstornoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(LancamentoResponse.fromEntity(lancamentoService.estornar(id, request)));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        lancamentoService.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
