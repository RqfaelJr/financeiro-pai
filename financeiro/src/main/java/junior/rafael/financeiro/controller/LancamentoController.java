package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.request.ConciliacaoRequest;
import junior.rafael.financeiro.request.EstornoRequest;
import junior.rafael.financeiro.request.FiltroLancamentos;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.response.LancamentoResponse;
import junior.rafael.financeiro.service.LancamentoService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/lancamentos")
@RequiredArgsConstructor
public class LancamentoController {

    private final LancamentoService lancamentoService;

    @GetMapping
    @Transactional(readOnly = true)
    public List<LancamentoResponse> listar(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
            @RequestParam(required = false) String titularidade,
            @RequestParam(required = false) Long contaId,
            @RequestParam(required = false) Natureza lado,
            @RequestParam(required = false) String texto) {
        // Titular vazio ou CONSOLIDADO = todos
        Titularidade titular = Parametros.titularidade(titularidade);
        return lancamentoService.listar(new FiltroLancamentos(inicio, fim, titular, contaId, lado, texto)).stream()
                .map(LancamentoResponse::fromEntity).toList();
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

    /** Conciliação rápida (DCO e Lançamentos): corpo {"conciliado": true|false}. */
    @PostMapping("/{id}/conciliacao")
    @Transactional
    public LancamentoResponse conciliar(@PathVariable Long id, @RequestBody ConciliacaoRequest request) {
        return LancamentoResponse.fromEntity(lancamentoService.conciliar(id, request.conciliado()));
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        lancamentoService.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
