package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.importacao.ImportacaoCimResultado;
import junior.rafael.financeiro.importacao.ImportacaoCimService;
import junior.rafael.financeiro.importacao.ImportacaoOrcamentoResultado;
import junior.rafael.financeiro.importacao.ImportacaoOrcamentoService;
import junior.rafael.financeiro.importacao.ImportacaoResultado;
import junior.rafael.financeiro.importacao.ImportacaoService;
import junior.rafael.financeiro.importacao.PacoteCargaInicial;
import junior.rafael.financeiro.importacao.SituacaoCim;
import junior.rafael.financeiro.importacao.TipoCsv;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.nio.charset.StandardCharsets;

@RestController
@RequestMapping("/api/v1/importacao")
@RequiredArgsConstructor
public class ImportacaoController {

    private final ImportacaoService importacaoService;
    private final ImportacaoOrcamentoService importacaoOrcamentoService;
    private final ImportacaoCimService importacaoCimService;

    /** CIM do FCCP (export_controle_mari_2027.csv, UTF-8 sem BOM, ";", ponto decimal); simular=true só mostra a prévia. */
    @PostMapping(value = "/cim", consumes = {"text/csv", "text/plain", "application/octet-stream"})
    public ImportacaoCimResultado importarCim(@RequestBody byte[] csv, @RequestParam(defaultValue = "false") boolean simular) {
        return importacaoCimService.importar(new String(csv, StandardCharsets.UTF_8), simular);
    }

    @GetMapping("/cim")
    public SituacaoCim situacaoCim(@RequestParam int exercicio) {
        return importacaoCimService.situacao(exercicio);
    }

    /** Com simular=true devolve a prévia (contratos com a conta sugerida) sem gravar nada. */
    @PostMapping("/pacote-carga-inicial")
    public ImportacaoResultado importarCargaInicial(@RequestBody PacoteCargaInicial pacote,
                                                    @RequestParam(defaultValue = "false") boolean simular) {
        return importacaoService.importar(pacote, simular);
    }

    /** CSVs individuais (UTF-8, separador ";"), corpo text/csv. */
    @PostMapping(value = "/plano-contas", consumes = {"text/csv", "text/plain"})
    public ImportacaoResultado importarPlanoDeContas(@RequestBody byte[] csv, @RequestParam(defaultValue = "false") boolean simular) {
        return importacaoService.importarCsv(TipoCsv.PLANO_CONTAS, new String(csv, StandardCharsets.UTF_8), simular);
    }

    @PostMapping(value = "/inventario-passivos", consumes = {"text/csv", "text/plain"})
    public ImportacaoResultado importarInventario(@RequestBody byte[] csv, @RequestParam(defaultValue = "false") boolean simular) {
        return importacaoService.importarCsv(TipoCsv.INVENTARIO_PASSIVOS, new String(csv, StandardCharsets.UTF_8), simular);
    }

    @PostMapping(value = "/lancamentos", consumes = {"text/csv", "text/plain"})
    public ImportacaoResultado importarLancamentos(@RequestBody byte[] csv, @RequestParam(defaultValue = "false") boolean simular) {
        return importacaoService.importarCsv(TipoCsv.LANCAMENTOS, new String(csv, StandardCharsets.UTF_8), simular);
    }

    /** Planilha inteira em .xlsx: lê a aba 6_Orcamento_Fluxo_Anual. */
    @PostMapping(value = "/orcamento", consumes = {"application/octet-stream",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"})
    public ImportacaoOrcamentoResultado importarOrcamento(@RequestBody byte[] xlsx, @RequestParam int exercicio,
                                                          @RequestParam(defaultValue = "false") boolean simular) {
        return importacaoOrcamentoService.importar(exercicio, xlsx, simular);
    }

    /** Layout de 10 colunas da aba Realizado; a conta de cada linha sai do de-para Categoria + Tipo. */
    @PostMapping(value = "/realizado", consumes = {"text/csv", "text/plain"})
    public ImportacaoResultado importarRealizado(@RequestBody byte[] csv, @RequestParam(defaultValue = "false") boolean simular) {
        return importacaoService.importarCsv(TipoCsv.REALIZADO, new String(csv, StandardCharsets.UTF_8), simular);
    }
}
