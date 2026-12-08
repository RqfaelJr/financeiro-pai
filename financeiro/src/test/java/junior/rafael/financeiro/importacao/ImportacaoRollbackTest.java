package junior.rafael.financeiro.importacao;

import com.fasterxml.jackson.databind.ObjectMapper;
import junior.rafael.financeiro.TestcontainersConfiguration;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.importacao.PacoteCargaInicial.LancamentoImportado;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.LancamentoRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Fora da transação do teste (sem @IntegrationTest), para provar que o importador desfaz de verdade
 * o que já gravou quando falha no meio da carga.
 */
@SpringBootTest
@Import(TestcontainersConfiguration.class)
class ImportacaoRollbackTest {

    @Autowired
    ImportacaoService importacaoService;
    @Autowired
    ContaRepository contaRepository;
    @Autowired
    ContratoPassivoRepository contratoRepository;
    @Autowired
    LancamentoRepository lancamentoRepository;
    @Autowired
    ObjectMapper objectMapper;
    @Autowired
    JdbcTemplate jdbc;

    @AfterEach
    void limpar() {
        jdbc.execute("truncate table partida, lancamento, contrato_passivo, conta restart identity cascade");
    }

    @Test
    void falhaNoUltimoLancamentoDesfazContasAberturasEContratos() throws IOException {
        PacoteCargaInicial original = pacote();
        List<LancamentoImportado> lancamentos = new ArrayList<>(original.lancamentosIniciais());
        int ultimo = lancamentos.size() - 1;
        LancamentoImportado l = lancamentos.get(ultimo);
        lancamentos.set(ultimo, new LancamentoImportado(l.idExterno(), l.dataCompetencia(), l.titularidade(), l.categoria(),
                "9.9.9.99 - Conta inexistente", l.contaCredito(), l.descricao(), l.valor()));

        assertThatThrownBy(() -> importacaoService.importar(original.comLancamentos(lancamentos), false))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTA_INEXISTENTE");

        assertThat(contaRepository.count()).isZero();
        assertThat(contratoRepository.count()).isZero();
        assertThat(lancamentoRepository.count()).isZero();
    }

    private PacoteCargaInicial pacote() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/carga/pacote-carga-inicial-2027.json")) {
            return objectMapper.readValue(in, PacoteCargaInicial.class);
        }
    }
}
