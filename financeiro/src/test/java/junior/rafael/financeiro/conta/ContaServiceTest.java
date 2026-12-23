package junior.rafael.financeiro.conta;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.NaturezaConta;
import junior.rafael.financeiro.domain.conta.StatusConta;
import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.LancamentoService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class ContaServiceTest {

    @Autowired
    ContaService contaService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContaRepository contaRepository;

    @Test
    void criarAnaliticaGeraAsSinteticasAcimaComTitulosDoAnexoI() {
        Conta banco = contaService.criar(analitica("1.1.1.01", "Banco do Brasil — Conta Corrente"));

        assertThat(banco.getTipo()).isEqualTo(TipoConta.ANALITICA);
        assertThat(banco.getNatureza()).isEqualTo(NaturezaConta.DEVEDORA);

        Conta subgrupo = contaRepository.findByCodigo("1.1.1").orElseThrow();
        Conta grupo = contaRepository.findByCodigo("1.1").orElseThrow();
        Conta classe = contaRepository.findByCodigo("1").orElseThrow();

        assertThat(banco.getPai()).isEqualTo(subgrupo);
        assertThat(subgrupo.getPai()).isEqualTo(grupo);
        assertThat(grupo.getPai()).isEqualTo(classe);
        assertThat(classe.getPai()).isNull();

        assertThat(List.of(subgrupo, grupo, classe)).allMatch(c -> c.getTipo() == TipoConta.SINTETICA);
        assertThat(classe.getTitulo()).isEqualTo("ATIVO");
        assertThat(grupo.getTitulo()).isEqualTo("Ativo Circulante");
        assertThat(subgrupo.getTitulo()).isEqualTo("Disponibilidades");
    }

    @Test
    void segundaAnaliticaReaproveitaAsSinteticasExistentes() {
        contaService.criar(analitica("2.1.2.01", "Cartão de Crédito a Pagar — Ourocard"));
        Conta nubank = contaService.criar(analitica("2.1.2.02", "Cartão de Crédito a Pagar — Nubank"));

        assertThat(nubank.getNatureza()).isEqualTo(NaturezaConta.CREDORA);
        assertThat(contaRepository.findAll()).extracting(Conta::getCodigo)
                .containsExactlyInAnyOrder("2", "2.1", "2.1.2", "2.1.2.01", "2.1.2.02");
    }

    @Test
    void rejeitaCodigoForaDaMascara() {
        assertThatThrownBy(() -> contaService.criar(analitica("1.1.01", "Mal formada")))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CODIGO_INVALIDO");
    }

    @Test
    void rejeitaCodigoRepetido() {
        contaService.criar(analitica("1.1.1.01", "Banco do Brasil"));

        assertThatThrownBy(() -> contaService.criar(analitica("1.1.1.01", "Outro banco")))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CODIGO_DUPLICADO");
    }

    @Test
    void contaComPartidasTravaOCodigoMasPodeSerInativadaComSaldoZerado() {
        Conta banco = contaService.criar(analitica("1.1.1.01", "Banco do Brasil"));
        Conta salario = contaService.criar(analitica("4.1.1.01", "Salários ou Rendas"));
        lancar(banco, salario, "100.00");

        // Com lançamento: título muda, código (classe, subgrupo, natureza) não
        contaService.editar(banco.getId(), analitica("1.1.1.01", "Banco do Brasil — Conta Única"));
        assertThat(contaRepository.findById(banco.getId()).orElseThrow().getTitulo()).isEqualTo("Banco do Brasil — Conta Única");
        assertThatThrownBy(() -> contaService.editar(banco.getId(), analitica("1.1.1.02", "Banco do Brasil")))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CODIGO_IMUTAVEL");
        // Patrimonial com saldo não inativa; resultado (classe 4) inativa com qualquer saldo
        assertThatThrownBy(() -> contaService.inativar(banco.getId()))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTA_COM_SALDO");

        lancar(salario, banco, "100.00");
        contaService.inativar(banco.getId());

        assertThat(contaRepository.findById(banco.getId()).orElseThrow().getStatus()).isEqualTo(StatusConta.INATIVA);
        assertThat(contaService.listarLancaveis()).extracting(Conta::getCodigo).containsExactly("4.1.1.01");

        contaService.reativar(banco.getId());
        assertThat(contaRepository.findById(banco.getId()).orElseThrow().getStatus()).isEqualTo(StatusConta.ATIVA);
    }

    @Test
    void contaSemLancamentoMudaDeCodigoClasseENatureza() {
        Conta conta = contaService.criar(analitica("1.1.1.02", "Cadastrada no lugar errado"));

        contaService.editar(conta.getId(), analitica("2.1.4.02", "Valores de terceiros"));

        Conta movida = contaRepository.findById(conta.getId()).orElseThrow();
        assertThat(movida.getCodigo()).isEqualTo("2.1.4.02");
        assertThat(movida.getNatureza()).isEqualTo(NaturezaConta.CREDORA);
        assertThat(movida.getPai().getCodigo()).isEqualTo("2.1.4");
        assertThat(contaRepository.findByCodigo("1.1.1.02")).isEmpty();
        assertThatThrownBy(() -> contaService.editar(conta.getId(), analitica("2.1.4", "Sem máscara")))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CODIGO_INVALIDO");
    }

    @Test
    void saldoDaSinteticaEhASomaDasAnaliticasFilhas() {
        Conta banco = contaService.criar(analitica("1.1.1.01", "Banco do Brasil"));
        Conta caixa = contaService.criar(analitica("1.1.1.02", "Dinheiro em Espécie"));
        Conta salario = contaService.criar(analitica("4.1.1.01", "Salários ou Rendas"));
        lancar(banco, salario, "1000.00");
        lancar(caixa, salario, "250.00");

        LocalDate ate = LocalDate.of(2027, 12, 31);
        assertThat(contaService.saldo("1.1.1.01", ate)).isEqualByComparingTo("1000.00");
        assertThat(contaService.saldo("1.1.1", ate)).isEqualByComparingTo("1250.00");
        assertThat(contaService.saldo("1", ate)).isEqualByComparingTo("1250.00");
        assertThat(contaService.saldo("4", ate)).isEqualByComparingTo("1250.00");
    }

    private void lancar(Conta debito, Conta credito, String valor) {
        lancamentoService.criar(new LancamentoRequest(LocalDate.of(2027, 1, 5), "teste", Titularidade.COMUM, null, null,
                List.of(new PartidaRequest(debito.getId(), Natureza.D, new BigDecimal(valor)),
                        new PartidaRequest(credito.getId(), Natureza.C, new BigDecimal(valor)))));
    }

    private static ContaRequest analitica(String codigo, String titulo) {
        return new ContaRequest(codigo, titulo, ClassificacaoDfc.OPERACIONAL, null, null);
    }
}
