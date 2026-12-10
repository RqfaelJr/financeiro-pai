package junior.rafael.financeiro;

import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.LancamentoService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** As regras que o serviço aplica também ficam no banco (@Check), contra gravação por fora da API. */
@IntegrationTest
class RestricoesDoBancoTest {

    @Autowired
    ContaService contaService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContratoService contratoService;
    @Autowired
    JdbcTemplate jdbc;

    @Test
    void naturezaDaPartidaSoAceitaDOuC() {
        Conta banco = contaService.criar(new ContaRequest("1.1.1.01", "Banco", ClassificacaoDfc.NAO_SE_APLICA, null, null));
        Conta salario = contaService.criar(new ContaRequest("4.1.1.01", "Salários", ClassificacaoDfc.OPERACIONAL, null, null));
        lancamentoService.criar(new LancamentoRequest(LocalDate.of(2027, 1, 5), "Folha", Titularidade.RAFAEL, null, null, List.of(
                new PartidaRequest(banco.getId(), Natureza.D, new BigDecimal("10.00")),
                new PartidaRequest(salario.getId(), Natureza.C, new BigDecimal("10.00")))));

        assertThatThrownBy(() -> jdbc.update("update partida set natureza = 'X'"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"saldo_devedor_inicial", "taxa_mensal", "parcelasavencer"})
    void contratoNaoAceitaValorNegativo(String coluna) {
        Conta emprestimos = contaService.criar(new ContaRequest("2.1.1.01", "Empréstimos", ClassificacaoDfc.FINANCIAMENTO, null, null));
        contratoService.criar(new ContratoRequest("Consignado", "C-1", emprestimos.getId(), Titularidade.RAFAEL,
                new BigDecimal("100.00"), new BigDecimal("100.00"), new BigDecimal("10.00"), 10, new BigDecimal("1.50"),
                null, StatusContrato.ATIVO, LocalDate.of(2027, 1, 1), null, null, false));

        assertThatThrownBy(() -> jdbc.update("update contrato_passivo set " + coluna + " = -1"))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
