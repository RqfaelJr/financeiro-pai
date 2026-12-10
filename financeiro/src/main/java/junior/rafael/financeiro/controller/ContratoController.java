package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.request.AjusteContratoRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.PagamentoParcelaRequest;
import junior.rafael.financeiro.response.AvalancheResponse;
import junior.rafael.financeiro.response.ContratoResponse;
import junior.rafael.financeiro.response.LancamentoResponse;
import junior.rafael.financeiro.service.ContratoService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v1/contratos")
@RequiredArgsConstructor
public class ContratoController {

    private final ContratoService contratoService;

    @GetMapping
    public List<ContratoResponse> listar() {
        return contratoService.listar();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<ContratoResponse> criar(@RequestBody ContratoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(contratoService.response(contratoService.criar(request)));
    }

    @PutMapping("/{id}")
    @Transactional
    public ContratoResponse editar(@PathVariable Long id, @RequestBody ContratoRequest request) {
        return contratoService.response(contratoService.editar(id, request));
    }

    @GetMapping("/avalanche")
    public AvalancheResponse avalanche(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate referencia) {
        return contratoService.avalanche(referencia == null ? LocalDate.now() : referencia);
    }

    @GetMapping("/{id}/pagamentos/sugestao")
    public PagamentoParcelaRequest sugerirPagamento(@PathVariable Long id,
                                                    @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                                                    @RequestParam(required = false) Long contaPagamentoId) {
        return contratoService.sugerirPagamento(id, data, contaPagamentoId);
    }

    @PostMapping("/{id}/pagamentos")
    @Transactional
    public ResponseEntity<LancamentoResponse> pagarParcela(@PathVariable Long id, @RequestBody PagamentoParcelaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(LancamentoResponse.fromEntity(contratoService.pagarParcela(id, request)));
    }

    @PostMapping("/{id}/ajustes")
    @Transactional
    public ResponseEntity<LancamentoResponse> ajustar(@PathVariable Long id, @RequestBody AjusteContratoRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(LancamentoResponse.fromEntity(contratoService.ajustar(id, request)));
    }
}
