package junior.rafael.financeiro.importacao;

import com.fasterxml.jackson.databind.ObjectMapper;
import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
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
    ContratoPassivoRepository contratoRepository;
    @Autowired
    ObjectMapper objectMapper;

    @Test
    void pacoteRealFechaOBalancoDeAberturaEmTodasAsVisoes() throws Exception {
        ImportacaoResultado resultado = importacaoService.importar(
                objectMapper.readValue(Files.readString(PACOTE), PacoteCargaInicial.class), false);

        assertThat(resultado.lancamentosCriados()).isZero();
        assertThat(contaRepository.findByCodigo("1.1.3.01")).isPresent();
        assertThat(contaRepository.findByCodigo("4.3.2.01")).isPresent();
        // Norma 3 ("Separação de Contas"): contas próprias para os gastos variáveis
        assertThat(contaRepository.findAll()).filteredOn(c -> c.isGastoVariavel())
                .extracting(c -> c.getCodigo())
                .containsExactlyInAnyOrder("3.2.2.03", "3.3.2.01", "3.4.2.01", "3.6.1.03");

        // Inventário da planilha: 11 contratos (fatura Magalu quitada em 20/12, fora para bater com a aba 6); consignados
        // BB e empréstimos Fusesc descontados em folha
        assertThat(contratoRepository.count()).isEqualTo(11);
        assertThat(contratoRepository.findByIdExterno("DIV-02")).isEmpty();
        assertThat(contaRepository.findByCodigo("2.1.2.03")).isPresent(); // a conta fica, zerada, para faturas futuras
        assertThat(contratoRepository.findAll()).filteredOn(ContratoPassivo::isDescontoEmFolha)
                .extracting(ContratoPassivo::getIdExterno)
                .containsExactlyInAnyOrder("DIV-03", "DIV-04", "DIV-05", "DIV-07", "DIV-08", "DIV-09");
        // Crédito Salário: a parcela cobre os juros do mês (7.513,19 × 6,81% = 511,65 < 524,22)
        ContratoPassivo salario = contratoRepository.findByIdExterno("DIV-01").orElseThrow();
        assertThat(salario.getSaldoDevedorInicial().multiply(salario.getTaxaMensal()).movePointLeft(2))
                .isLessThan(salario.getValorParcela());

        BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(ABERTURA, null);
        assertThat(bp.totalAtivo()).isEqualByComparingTo("394200.93"); // BB e VA com saldos fictícios (carga/LEIA-ME.md)
        assertThat(bp.totalPassivo()).isEqualByComparingTo("332727.57");
        assertThat(bp.totalPatrimonioLiquido()).isEqualByComparingTo("61473.36");

        BigDecimal somaDosTitulares = BigDecimal.ZERO;
        for (Titularidade t : Titularidade.values()) {
            BalancoPatrimonialResponse doTitular = relatorioService.balancoPatrimonial(ABERTURA, t);
            assertThat(doTitular.totalAtivo()).isEqualByComparingTo(doTitular.totalPassivoEPatrimonioLiquido());
            somaDosTitulares = somaDosTitulares.add(doTitular.totalPatrimonioLiquido());
        }
        assertThat(somaDosTitulares).isEqualByComparingTo(bp.totalPatrimonioLiquido());
    }
}
