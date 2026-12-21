package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.response.BalanceteResponse;
import junior.rafael.financeiro.response.BfResponse;
import junior.rafael.financeiro.response.BoResponse;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.response.DfcResponse;
import junior.rafael.financeiro.response.DreResponse;
import junior.rafael.financeiro.response.RazaoResponse;
import junior.rafael.financeiro.service.BalancoFinanceiroService;
import junior.rafael.financeiro.service.BalancoOrcamentarioService;
import junior.rafael.financeiro.service.DemonstracaoFluxosCaixaService;
import junior.rafael.financeiro.service.RelatorioService;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Locale;

/** titularidade: RAFAEL, MARISA, COMUM ou CONSOLIDADO (padrão). */
@RestController
@RequestMapping("/api/v1/relatorios")
@RequiredArgsConstructor
public class RelatorioController {

    private final RelatorioService relatorioService;
    private final BalancoOrcamentarioService boService;
    private final BalancoFinanceiroService bfService;
    private final DemonstracaoFluxosCaixaService dfcService;

    @GetMapping("/balancete")
    public BalanceteResponse balancete(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                                       @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
                                       @RequestParam(required = false) String titularidade) {
        return relatorioService.balancete(inicio, fim, titularidade(titularidade));
    }

    @GetMapping("/razao")
    public RazaoResponse razao(@RequestParam String conta,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate inicio,
                               @RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fim,
                               @RequestParam(required = false) String titularidade) {
        return relatorioService.razao(conta, inicio, fim, titularidade(titularidade));
    }

    @GetMapping("/bp")
    public BalancoPatrimonialResponse balancoPatrimonial(@RequestParam @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate data,
                                                         @RequestParam(required = false) String titularidade) {
        return relatorioService.balancoPatrimonial(data, titularidade(titularidade));
    }

    /** periodicidade MES (periodo 1–12), TRIMESTRE (1–4) ou ANO (sem periodo). */
    @GetMapping("/dre")
    public DreResponse dre(@RequestParam RelatorioService.Periodicidade periodicidade, @RequestParam int ano,
                           @RequestParam(required = false) Integer periodo,
                           @RequestParam(required = false) String titularidade) {
        return relatorioService.dre(periodicidade, ano, periodo, titularidade(titularidade));
    }

    /** Balanço Orçamentário: periodicidade MES (periodo 1–12), TRIMESTRE (1–4) ou ANO (sem periodo). */
    @GetMapping("/bo")
    public BoResponse bo(@RequestParam RelatorioService.Periodicidade periodicidade, @RequestParam int ano,
                         @RequestParam(required = false) Integer periodo,
                         @RequestParam(required = false) String titularidade) {
        return boService.bo(periodicidade, ano, periodo, titularidade(titularidade));
    }

    /** Balanço Financeiro, com o período anterior de mesmo tamanho ao lado. */
    @GetMapping("/bf")
    public BfResponse bf(@RequestParam RelatorioService.Periodicidade periodicidade, @RequestParam int ano,
                         @RequestParam(required = false) Integer periodo,
                         @RequestParam(required = false) String titularidade) {
        return bfService.bf(periodicidade, ano, periodo, titularidade(titularidade));
    }

    /** Demonstração dos Fluxos de Caixa, conciliada com o caixa do BF, com o período anterior ao lado. */
    @GetMapping("/dfc")
    public DfcResponse dfc(@RequestParam RelatorioService.Periodicidade periodicidade, @RequestParam int ano,
                           @RequestParam(required = false) Integer periodo,
                           @RequestParam(required = false) String titularidade) {
        return dfcService.dfc(periodicidade, ano, periodo, titularidade(titularidade));
    }

    private static Titularidade titularidade(String valor) {
        if (valor == null || valor.isBlank() || valor.equalsIgnoreCase("CONSOLIDADO")) {
            return null;
        }
        try {
            return Titularidade.valueOf(valor.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException e) {
            throw new RegraContabilException("TITULARIDADE_INVALIDA", "Titularidade desconhecida: " + valor);
        }
    }
}
