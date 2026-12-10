package junior.rafael.financeiro.lancamento;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.StatusConta;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.service.LancamentoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static junior.rafael.financeiro.support.Contas.analitica;
import static junior.rafael.financeiro.support.Contas.inativa;
import static junior.rafael.financeiro.support.Contas.sintetica;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@IntegrationTest
class LancamentoServiceTest {

    @Autowired
    LancamentoService service;
    @Autowired
    ContaRepository contaRepository;

    Conta banco;
    Conta previdencia;
    Conta planoSaude;
    Conta salario;

    @BeforeEach
    void contas() {
        banco = analitica(contaRepository, "1.1.1.01", "Banco do Brasil — Conta Corrente");
        previdencia = analitica(contaRepository, "1.2.2.01", "Previdência Privada");
        planoSaude = analitica(contaRepository, "3.4.2.02", "Plano de Saúde Familiar");
        salario = analitica(contaRepository, "4.1.1.01", "Salários ou Rendas");
    }

    @Test
    void rejeitaDebitosDiferentesDosCreditos() {
        var request = lancamento(
                debito(banco, "100.00"),
                credito(salario, "99.99"));

        assertThatThrownBy(() -> service.criar(request))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("PARTIDAS_DESBALANCEADAS");
    }

    @Test
    void rejeitaPartidaComValorZeroOuNegativo() {
        var request = lancamento(
                debito(banco, "-10.00"),
                credito(salario, "-10.00"));

        assertThatThrownBy(() -> service.criar(request))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("VALOR_INVALIDO");
    }

    @Test
    void rejeitaValorComMaisDeDuasCasasDecimais() {
        // 0,005 + 0,005 = 0,01 no serviço, mas a coluna (scale 2) gravaria 0,01 + 0,01 contra 0,01
        var request = lancamento(
                debito(banco, "0.005"),
                debito(previdencia, "0.005"),
                credito(salario, "0.01"));

        assertThatThrownBy(() -> service.criar(request))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("VALOR_INVALIDO");
    }

    @Test
    void editarMantendoPartidaEmContaInativadaDepoisEhPermitido() {
        Lancamento original = service.criar(lancamento(debito(banco, "10.00"), credito(salario, "10.00")));
        banco.setStatus(StatusConta.INATIVA);

        Lancamento editado = service.editar(original.getId(), lancamento(debito(banco, "12.00"), credito(salario, "12.00")));

        assertThat(editado.totalDebitos()).isEqualByComparingTo("12.00");
    }

    @Test
    void editarNaoIncluiContaInativaQueNaoEstavaNoLancamento() {
        Lancamento original = service.criar(lancamento(debito(banco, "10.00"), credito(salario, "10.00")));
        Conta antiga = inativa(contaRepository, "1.1.1.02", "Conta encerrada");

        assertThatThrownBy(() -> service.editar(original.getId(), lancamento(debito(antiga, "10.00"), credito(salario, "10.00"))))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTA_NAO_LANCAVEL");
    }

    @Test
    void rejeitaPartidaEmContaSintetica() {
        Conta grupo = sintetica(contaRepository, "1.1.1", "Disponibilidades");
        var request = lancamento(
                debito(grupo, "10.00"),
                credito(salario, "10.00"));

        assertThatThrownBy(() -> service.criar(request))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTA_NAO_LANCAVEL");
    }

    @Test
    void rejeitaPartidaEmContaInativa() {
        Conta antiga = inativa(contaRepository, "1.1.1.02", "Conta encerrada");
        var request = lancamento(
                debito(antiga, "10.00"),
                credito(salario, "10.00"));

        assertThatThrownBy(() -> service.criar(request))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("CONTA_NAO_LANCAVEL");
    }

    @Test
    void rejeitaLancamentoSemPeloMenosUmDebitoEUmCredito() {
        var request = lancamento(debito(banco, "10.00"));

        assertThatThrownBy(() -> service.criar(request))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("PARTIDAS_INCOMPLETAS");
    }

    @Test
    void aceitaLancamentoCompostoDaFolha() {
        var request = lancamento(
                debito(banco, "5220.00"),
                debito(previdencia, "362.90"),
                debito(planoSaude, "794.04"),
                credito(salario, "6376.94"));

        Lancamento salvo = service.criar(request);

        assertThat(salvo.getId()).isNotNull();
        assertThat(salvo.getPartidas()).hasSize(4);
        assertThat(salvo.totalDebitos()).isEqualByComparingTo("6376.94");
        assertThat(salvo.totalCreditos()).isEqualByComparingTo("6376.94");
    }

    @Test
    void rejeitaIdExternoRepetido() {
        service.criar(lancamentoComIdExterno("LAN-2027-0001", debito(banco, "10.00"), credito(salario, "10.00")));

        var repetido = lancamentoComIdExterno("LAN-2027-0001", debito(banco, "20.00"), credito(salario, "20.00"));

        assertThatThrownBy(() -> service.criar(repetido))
                .isInstanceOf(RegraContabilException.class)
                .extracting("codigo").isEqualTo("ID_EXTERNO_DUPLICADO");
    }

    private static LancamentoRequest lancamento(PartidaRequest... partidas) {
        return lancamentoComIdExterno(null, partidas);
    }

    private static LancamentoRequest lancamentoComIdExterno(String idExterno, PartidaRequest... partidas) {
        return new LancamentoRequest(LocalDate.of(2027, 1, 5), "Folha Rafael Jan/2027", Titularidade.RAFAEL,
                "Salários ou Rendas", idExterno, List.of(partidas));
    }

    private static PartidaRequest debito(Conta conta, String valor) {
        return new PartidaRequest(conta.getId(), Natureza.D, new BigDecimal(valor));
    }

    private static PartidaRequest credito(Conta conta, String valor) {
        return new PartidaRequest(conta.getId(), Natureza.C, new BigDecimal(valor));
    }
}
