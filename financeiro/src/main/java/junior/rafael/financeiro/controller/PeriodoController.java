package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.request.ReaberturaRequest;
import junior.rafael.financeiro.response.PeriodosResponse;
import junior.rafael.financeiro.service.PeriodoService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.time.YearMonth;

/** Fechamento mensal; o mês vai no caminho como "2027-01". */
@RestController
@RequestMapping("/api/v1/periodos")
@RequiredArgsConstructor
public class PeriodoController {

    private final PeriodoService periodoService;

    @GetMapping
    public PeriodosResponse listar() {
        return periodoService.listar();
    }

    @PostMapping("/{mes}/fechar")
    public PeriodosResponse fechar(@PathVariable String mes) {
        periodoService.fechar(YearMonth.parse(mes));
        return periodoService.listar();
    }

    @PostMapping("/{mes}/reabrir")
    public PeriodosResponse reabrir(@PathVariable String mes, @RequestBody ReaberturaRequest request) {
        periodoService.reabrir(YearMonth.parse(mes), request.justificativa());
        return periodoService.listar();
    }
}
