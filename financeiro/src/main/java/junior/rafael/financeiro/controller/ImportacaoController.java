package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.domain.importacao.RegistroImportacao.Formato;
import junior.rafael.financeiro.importacao.HistoricoImportacaoService;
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
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Importações. Cada importação efetiva (sem simular) entra no Histórico de Importações com formato, escopo, arquivo e
 * resumo; arquivo é o nome do arquivo escolhido na tela (opcional).
 */
@RestController
@RequestMapping("/api/v1/importacao")
@RequiredArgsConstructor
public class ImportacaoController {

    private final ImportacaoService importacaoService;
    private final ImportacaoOrcamentoService importacaoOrcamentoService;
    private final ImportacaoCimService importacaoCimService;
    private final HistoricoImportacaoService historico;

    /** Histórico de importações / cargas, da mais recente para a mais antiga (append-only). */
    @GetMapping("/historico")
    public List<HistoricoImportacaoService.Registro> historico() {
        return historico.listar();
    }

    /** CIM do FCCP (export_controle_mari_2027.csv, UTF-8 sem BOM, ";", ponto decimal); simular=true só mostra a prévia. */
    @PostMapping(value = "/cim", consumes = {"text/csv", "text/plain", "application/octet-stream"})
    public ImportacaoCimResultado importarCim(@RequestBody byte[] csv, @RequestParam(defaultValue = "false") boolean simular,
                                              @RequestParam(required = false) String arquivo) {
        return historico.registrar(Formato.CSV, arquivo, simular,
                () -> importacaoCimService.importar(new String(csv, StandardCharsets.UTF_8), simular),
                "CIM / FCCP Marisa", r -> "CIM / FCCP Marisa (" + r.meses().size() + " mês(es))",
                r -> String.join("; ", r.meses().stream().map(m -> m.mes() + " " + m.situacao().toLowerCase()
                        + ", PIX " + m.lancamento().toLowerCase()).toList()));
    }

    @GetMapping("/cim")
    public SituacaoCim situacaoCim(@RequestParam int exercicio) {
        return importacaoCimService.situacao(exercicio);
    }

    /** Com simular=true devolve a prévia (contratos com a conta sugerida) sem gravar nada. */
    @PostMapping("/pacote-carga-inicial")
    public ImportacaoResultado importarCargaInicial(@RequestBody PacoteCargaInicial pacote,
                                                    @RequestParam(defaultValue = "false") boolean simular,
                                                    @RequestParam(required = false) String arquivo) {
        return historico.registrar(Formato.JSON, arquivo, simular, () -> importacaoService.importar(pacote, simular),
                escopoDoPacote(pacote), r -> escopoDoPacote(pacote), ImportacaoController::resumo);
    }

    /** CSVs individuais (UTF-8, separador ";"), corpo text/csv. */
    @PostMapping(value = "/plano-contas", consumes = {"text/csv", "text/plain"})
    public ImportacaoResultado importarPlanoDeContas(@RequestBody byte[] csv, @RequestParam(defaultValue = "false") boolean simular,
                                                     @RequestParam(required = false) String arquivo) {
        return csv(TipoCsv.PLANO_CONTAS, "Plano de Contas", csv, simular, arquivo);
    }

    @PostMapping(value = "/inventario-passivos", consumes = {"text/csv", "text/plain"})
    public ImportacaoResultado importarInventario(@RequestBody byte[] csv, @RequestParam(defaultValue = "false") boolean simular,
                                                  @RequestParam(required = false) String arquivo) {
        return csv(TipoCsv.INVENTARIO_PASSIVOS, "Contratos / Inventário de Passivos", csv, simular, arquivo);
    }

    @PostMapping(value = "/lancamentos", consumes = {"text/csv", "text/plain"})
    public ImportacaoResultado importarLancamentos(@RequestBody byte[] csv, @RequestParam(defaultValue = "false") boolean simular,
                                                   @RequestParam(required = false) String arquivo) {
        return csv(TipoCsv.LANCAMENTOS, "Lançamentos", csv, simular, arquivo);
    }

    /** Planilha inteira em .xlsx: lê a aba 6_Orcamento_Fluxo_Anual. */
    @PostMapping(value = "/orcamento", consumes = {"application/octet-stream",
            "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"})
    public ImportacaoOrcamentoResultado importarOrcamento(@RequestBody byte[] xlsx, @RequestParam int exercicio,
                                                          @RequestParam(defaultValue = "false") boolean simular,
                                                          @RequestParam(required = false) String arquivo) {
        String escopo = "Orçamento " + exercicio + " (6_Orcamento_Fluxo_Anual)";
        return historico.registrar(Formato.XLSX, arquivo, simular,
                () -> importacaoOrcamentoService.importar(exercicio, xlsx, simular), escopo, r -> escopo,
                r -> r.itensCriados() + " rubrica(s) nova(s), " + r.itensAlterados() + " alterada(s) (viram alterações "
                        + "orçamentárias), " + r.itensSemMudanca() + " sem mudança"
                        + (r.avisos().isEmpty() ? "" : "; " + r.avisos().size() + " aviso(s)"));
    }

    /** Layout de 10 colunas da aba Realizado; a conta de cada linha sai do de-para Categoria + Tipo. */
    @PostMapping(value = "/realizado", consumes = {"text/csv", "text/plain"})
    public ImportacaoResultado importarRealizado(@RequestBody byte[] csv, @RequestParam(defaultValue = "false") boolean simular,
                                                 @RequestParam(required = false) String arquivo) {
        return csv(TipoCsv.REALIZADO, "Lançamentos (aba Realizado)", csv, simular, arquivo);
    }

    private ImportacaoResultado csv(TipoCsv tipo, String escopo, byte[] csv, boolean simular, String arquivo) {
        return historico.registrar(Formato.CSV, arquivo, simular,
                () -> importacaoService.importarCsv(tipo, new String(csv, StandardCharsets.UTF_8), simular),
                escopo, r -> escopo, ImportacaoController::resumo);
    }

    /** Módulos que o pacote JSON traz: plano de contas, contratos, saldos iniciais e lançamentos. */
    private static String escopoDoPacote(PacoteCargaInicial p) {
        List<String> partes = new ArrayList<>();
        int contas = Objects.requireNonNullElse(p.planoContas(), List.of()).size();
        int contratos = Objects.requireNonNullElse(p.inventarioPassivos(), List.of()).size();
        int lancamentos = Objects.requireNonNullElse(p.lancamentosIniciais(), List.of()).size();
        if (contas > 0) {
            partes.add("Plano de Contas (" + contas + ")");
            partes.add("Saldos iniciais");
        }
        if (contratos > 0) {
            partes.add("Contratos (" + contratos + ")");
        }
        if (lancamentos > 0) {
            partes.add("Lançamentos (" + lancamentos + ")");
        }
        return "Pacote completo: " + (partes.isEmpty() ? "vazio" : String.join(" · ", partes));
    }

    private static String resumo(ImportacaoResultado r) {
        return r.contasCriadas() + " conta(s) criada(s), " + r.contratosCriados() + " contrato(s) criado(s), "
                + r.lancamentosCriados() + " lançamento(s) criado(s), " + r.lancamentosIgnorados() + " já existente(s)"
                + (r.aberturas().isEmpty() ? "" : "; PL de abertura por titular: " + String.join(", ", r.aberturas().stream()
                .map(a -> a.titularidade() + " R$ " + a.patrimonioLiquido()).toList()));
    }
}
