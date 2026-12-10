package junior.rafael.financeiro.importacao;

import com.fasterxml.jackson.databind.ObjectMapper;
import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.service.RelatorioService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

/** O pacote que vai ao banco em 01/01/2027 (carga/ na raiz do repositório) importa e fecha o BP de abertura. */
@IntegrationTest
class PacoteCargaRealTest {

    static final Path PACOTE = Path.of("../carga/pacote-carga-inicial-2027.json");
    static final LocalDate ABERTURA = LocalDate.of(2027, 1, 1);

    @Autowired
    ImportacaoService importacaoService;
    @Autowired
    RelatorioService relatorioService;
    @Autowired
    ContaRepository contaRepository;
    @Autowired
    ObjectMapper objectMapper;

    @Test
    void pacoteRealFechaOBalancoDeAberturaEmTodasAsVisoes() throws Exception {
        ImportacaoResultado resultado = importacaoService.importar(
                objectMapper.readValue(Files.readString(PACOTE), PacoteCargaInicial.class), false);

        assertThat(resultado.lancamentosCriados()).isZero();
        assertThat(contaRepository.findByCodigo("1.1.3.01")).isPresent();
        assertThat(contaRepository.findByCodigo("4.3.2.01")).isPresent();

        BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(ABERTURA, null);
        assertThat(bp.totalAtivo()).isEqualByComparingTo("392102.93"); // + R$ 1,00 provisório em BB e em VA
        assertThat(bp.totalPassivo()).isEqualByComparingTo("334841.18");
        assertThat(bp.totalPatrimonioLiquido()).isEqualByComparingTo("57261.75");

        BigDecimal somaDosTitulares = BigDecimal.ZERO;
        for (Titularidade t : Titularidade.values()) {
            BalancoPatrimonialResponse doTitular = relatorioService.balancoPatrimonial(ABERTURA, t);
            assertThat(doTitular.totalAtivo()).isEqualByComparingTo(doTitular.totalPassivoEPatrimonioLiquido());
            somaDosTitulares = somaDosTitulares.add(doTitular.totalPatrimonioLiquido());
        }
        assertThat(somaDosTitulares).isEqualByComparingTo(bp.totalPatrimonioLiquido());
    }
}
