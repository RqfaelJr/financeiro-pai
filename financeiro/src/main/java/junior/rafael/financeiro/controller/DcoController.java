package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.response.DcoResponse;
import junior.rafael.financeiro.service.DcoService;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.time.YearMonth;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;

/** Aba "DCO (Orçamento)": mes no formato 2027-03; natureza TODAS, FIXAS ou VARIAVEIS. */
@RestController
@RequestMapping("/api/v1/dco")
@RequiredArgsConstructor
public class DcoController {

    private final DcoService dcoService;

    @GetMapping
    public DcoResponse painel(@RequestParam String mes, @RequestParam(required = false) String titularidade,
                              @RequestParam(defaultValue = "TODAS") String natureza) {
        String n = natureza.toUpperCase(Locale.ROOT);
        if (!List.of("TODAS", "FIXAS", "VARIAVEIS").contains(n)) {
            throw new RegraContabilException("NATUREZA_INVALIDA", "Natureza deve ser TODAS, FIXAS ou VARIAVEIS");
        }
        YearMonth competencia;
        try {
            competencia = YearMonth.parse(mes);
        } catch (DateTimeParseException e) {
            throw new RegraContabilException("PERIODO_INVALIDO", "Mês inválido: " + mes + " (use AAAA-MM)");
        }
        Parametros.exercicio(competencia.getYear());
        return dcoService.painel(competencia, Parametros.titularidade(titularidade), n);
    }
}
