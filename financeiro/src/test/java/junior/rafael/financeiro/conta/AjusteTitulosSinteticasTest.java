package junior.rafael.financeiro.conta;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.configuration.AjusteTitulosSinteticas;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.service.ContaService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import static org.assertj.core.api.Assertions.assertThat;

/** Sintéticas gravadas antes do título oficial ("Grupo 1.1.3") passam a usar o nome do PCF v1.3 na subida. */
@IntegrationTest
class AjusteTitulosSinteticasTest {

    @Autowired
    ContaService contaService;
    @Autowired
    ContaRepository contaRepository;
    @Autowired
    AjusteTitulosSinteticas ajuste;

    @Test
    void trocaSoORotuloGenericoPeloOficial() {
        contaService.criar(new ContaRequest("1.1.3.01", "Folha de Pagamento a Liquidar", ClassificacaoDfc.NAO_SE_APLICA, null, null));
        contaService.criar(new ContaRequest("1.1.9.01", "Conta de teste", ClassificacaoDfc.NAO_SE_APLICA, null, null));
        Conta transitorias = contaRepository.findByCodigo("1.1.3").orElseThrow();
        transitorias.setTitulo("Grupo 1.1.3");

        ajuste.run(null);

        assertThat(contaRepository.findByCodigo("1.1.3").orElseThrow().getTitulo()).isEqualTo("Contas Transitórias Operacionais");
        // Sem título oficial no PCF, o rótulo genérico fica
        assertThat(contaRepository.findByCodigo("1.1.9").orElseThrow().getTitulo()).isEqualTo("Grupo 1.1.9");
    }
}
