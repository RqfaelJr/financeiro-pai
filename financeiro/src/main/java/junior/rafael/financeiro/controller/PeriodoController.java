package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.request.FechamentoRequest;
import junior.rafael.financeiro.request.ReaberturaRequest;
import junior.rafael.financeiro.response.FechamentoResponse;
import junior.rafael.financeiro.response.PreValidacaoFechamentoResponse;
import junior.rafael.financeiro.response.PeriodosResponse;
import junior.rafael.financeiro.service.BackupService;
import junior.rafael.financeiro.service.FechamentoService;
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
    private final FechamentoService fechamentoService;
    private final BackupService backupService;

    @GetMapping
    public PeriodosResponse listar() {
        return periodoService.listar();
    }

    /** Etapa 1 do Modal de Fechamento: bloqueios, alertas e resumo do mês. */
    @GetMapping("/{mes}/pre-validacao")
    public PreValidacaoFechamentoResponse preValidacao(@PathVariable String mes) {
        return fechamentoService.preValidacao(YearMonth.parse(mes));
    }

    /**
     * Etapa 3: exige a conciliação da etapa 2 e devolve o protocolo de auditoria gravado no histórico. O backup roda
     * depois do commit do fechamento, para já conter o mês fechado.
     */
    @PostMapping("/{mes}/fechar")
    public FechamentoResponse fechar(@PathVariable String mes, @RequestBody(required = false) FechamentoRequest request) {
        String protocolo = fechamentoService.fechar(YearMonth.parse(mes), request);
        PeriodosResponse periodos = periodoService.listar();
        return new FechamentoResponse(protocolo, periodos.fechados(), periodos.historico(),
                backupService.backup("fechamento-" + protocolo));
    }

    @PostMapping("/{mes}/reabrir")
    public PeriodosResponse reabrir(@PathVariable String mes, @RequestBody ReaberturaRequest request) {
        periodoService.reabrir(YearMonth.parse(mes), request.justificativa());
        return periodoService.listar();
    }
}
