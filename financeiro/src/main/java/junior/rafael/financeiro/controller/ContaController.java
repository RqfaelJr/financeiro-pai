package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.response.ContaResponse;
import junior.rafael.financeiro.request.SaldoInicialRequest;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.ContaService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/v1/contas")
@RequiredArgsConstructor
public class ContaController {

    private final ContaService contaService;
    private final AberturaService aberturaService;

    @GetMapping
    @Transactional(readOnly = true)
    public List<ContaResponse> listar(@RequestParam(defaultValue = "false") boolean lancaveis) {
        var contas = lancaveis ? contaService.listarLancaveis() : contaService.listar();
        return contas.stream().map(ContaResponse::fromEntity).toList();
    }

    @PostMapping
    @Transactional
    public ResponseEntity<ContaResponse> criar(@RequestBody ContaRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(ContaResponse.fromEntity(contaService.criar(request)));
    }

    @PutMapping("/{id}")
    @Transactional
    public ContaResponse editar(@PathVariable Long id, @RequestBody ContaRequest request) {
        return ContaResponse.fromEntity(contaService.editar(id, request));
    }

    @PostMapping("/{id}/inativar")
    public ResponseEntity<Void> inativar(@PathVariable Long id) {
        contaService.inativar(id);
        return ResponseEntity.noContent().build();
    }

    /** Saldo em 01/01/2027: regrava o lançamento de abertura do titular. */
    @PutMapping("/{id}/saldo-inicial")
    public ResponseEntity<Void> definirSaldoInicial(@PathVariable Long id, @RequestBody SaldoInicialRequest request) {
        aberturaService.definirSaldoInicial(id, request.titularidade(), request.valor());
        return ResponseEntity.noContent().build();
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> excluir(@PathVariable Long id) {
        contaService.excluir(id);
        return ResponseEntity.noContent().build();
    }
}
