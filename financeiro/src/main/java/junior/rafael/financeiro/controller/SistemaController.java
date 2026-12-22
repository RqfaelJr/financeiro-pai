package junior.rafael.financeiro.controller;

import junior.rafael.financeiro.response.SobreResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Selo "Sobre o Sistema": versões vêm de scf.versoes.* no application.properties. */
@RestController
@RequestMapping("/api/v1/sistema")
public class SistemaController {

    private final SobreResponse sobre;

    public SistemaController(@Value("${scf.versoes.manual-regras}") String manualRegras,
                             @Value("${scf.versoes.pcasp}") String pcasp,
                             @Value("${scf.versoes.orcamento}") String orcamento,
                             @Value("${scf.versoes.planilha}") String planilha) {
        this.sobre = new SobreResponse("Sistema Contábil Familiar (SCF)", 2027, manualRegras, pcasp, orcamento, planilha);
    }

    @GetMapping("/sobre")
    public SobreResponse sobre() {
        return sobre;
    }
}
