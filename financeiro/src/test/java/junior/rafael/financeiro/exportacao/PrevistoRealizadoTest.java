package junior.rafael.financeiro.exportacao;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.contrato.TipoAjuste;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.domain.orcamento.ItemOrcamento;
import junior.rafael.financeiro.request.AjusteContratoRequest;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.ContratoRequest;
import junior.rafael.financeiro.request.EstornoRequest;
import junior.rafael.financeiro.request.ItemOrcamentoRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PagamentoParcelaRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.response.BoResponse;
import junior.rafael.financeiro.response.PrevistoRealizadoLinha;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.BalancoOrcamentarioService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.ContratoService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.OrcamentoService;
import junior.rafael.financeiro.service.PrevistoRealizadoService;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Previsto × realizado por conta e mês (Manual 5.4, item 6.b.iii), no janeiro/2027 fictício do BO: parcela cheia na
 * conta do contrato, juros da parcela fora da 3.6.2, VA, deságio e contrapartida patronal fora.
 */
@IntegrationTest
class PrevistoRealizadoTest {

    static final LocalDate JAN = LocalDate.of(2027, 1, 5);

    @Autowired
    PrevistoRealizadoService service;
    @Autowired
    BalancoOrcamentarioService boService;
    @Autowired
    jakarta.persistence.EntityManager entityManager;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    ContaService contaService;
    @Autowired
    ContratoService contratoService;
    @Autowired
    OrcamentoService orcamentoService;
    @Autowired
    AberturaService aberturaService;

    Conta banco, va, folha, previdencia, emprestimos, atrasados, reservaPatronal, pensao, supermercadoVa, plano,
            juros, salario, salarioMarisa, extras, rendimentos, descontos;
    ContratoPassivo consignado, cdc, cooperforte;
    Lancamento pagamentoCdc;

    @BeforeEach
    void janeiro() {
        banco = conta("1.1.1.01", "Banco do Brasil", null, Titularidade.COMUM);
        va = conta("1.1.2.01", "Cartão VA", Regime.BENEFICIO_VA, Titularidade.COMUM);
        folha = conta("1.1.3.01", "Folha a Liquidar", null, Titularidade.COMUM);
        previdencia = conta("1.2.2.01", "Previdência Privada", null, Titularidade.RAFAEL);
        emprestimos = conta("2.1.1.01", "Empréstimos", null, Titularidade.RAFAEL);
        atrasados = conta("2.1.3.01", "Passivos em Atraso", null, Titularidade.RAFAEL);
        reservaPatronal = conta("2.3.3.01", "Reserva Patronal", null, Titularidade.RAFAEL);
        pensao = conta("3.2.1.01", "Pensões Fixas Obrigatórias", null, Titularidade.RAFAEL);
        supermercadoVa = conta("3.2.2.01", "Supermercado — VA", Regime.BENEFICIO_VA, Titularidade.COMUM);
        plano = conta("3.3.1.01", "Plano de Saúde Familiar", null, Titularidade.COMUM);
        juros = conta("3.6.2.01", "Juros, Encargos Financeiros e IOF", null, Titularidade.COMUM);
        salario = conta("4.1.1.01", "Salários — Rafael", null, Titularidade.RAFAEL);
        salarioMarisa = conta("4.1.1.02", "Salários — Marisa", null, Titularidade.MARISA);
        extras = conta("4.2.1.01", "Rendas Extras", null, Titularidade.RAFAEL);
        rendimentos = conta("4.3.1.01", "Rendimentos", null, Titularidade.RAFAEL);
        descontos = conta("4.3.2.01", "Descontos Obtidos em Acordos", null, Titularidade.COMUM);

        aberturaService.definirSaldoInicial(banco.getId(), Titularidade.RAFAEL, new BigDecimal("1000.00"));
        consignado = contrato("Consignado", "150.00", true, StatusContrato.ATIVO);
        cdc = contrato("CDC", "300.00", false, StatusContrato.ATIVO);
        cooperforte = contrato("Cooperforte", "0.00", false, StatusContrato.ATRASADO_ACORDO);

        // Orçamento: dotação inicial; o plano sobe para 850 em janeiro por alteração
        item(salario, "Salário bruto", GrupoOrcamentario.RECEITA_ORDINARIA, Titularidade.RAFAEL, "9000.00");
        item(salarioMarisa, "Salário Marisa", GrupoOrcamentario.RECEITA_ORDINARIA, Titularidade.MARISA, "2600.00");
        item(pensao, "Pensão Ana", GrupoOrcamentario.DESPESA_FIXA_SAUDE, Titularidade.RAFAEL, "366.24");
        ItemOrcamento planoItem = item(plano, "Plano", GrupoOrcamentario.DESPESA_FIXA_SAUDE, Titularidade.COMUM, "794.04");
        item(previdencia, "Aporte próprio", GrupoOrcamentario.APORTE_PREVIDENCIA, Titularidade.RAFAEL, "362.90");
        List<BigDecimal> novos = new ArrayList<>(planoItem.getValores());
        novos.set(0, new BigDecimal("850.00"));
        orcamentoService.editar(planoItem.getId(), new ItemOrcamentoRequest(2027, null, "Plano", null, null, null,
                novos, "Reajuste do plano"));

        // Folha: bruto na receita; plano, previdência e consignado saem da transitória; o líquido vai ao banco
        lancar(JAN, Titularidade.RAFAEL, p(folha, Natureza.D, "9000.00"), p(salario, Natureza.C, "9000.00"));
        lancar(JAN, Titularidade.RAFAEL, p(previdencia, Natureza.D, "362.90"), p(plano, Natureza.D, "794.04"),
                p(folha, Natureza.C, "1156.94"));
        contratoService.pagarParcela(consignado.getId(), new PagamentoParcelaRequest(JAN, folha.getId(),
                new BigDecimal("75.00"), new BigDecimal("75.00")));
        lancar(JAN, Titularidade.RAFAEL, p(banco, Natureza.D, "7693.06"), p(folha, Natureza.C, "7693.06"));

        // CDC no banco: 350 pagos contra parcela de 300 (50 de amortização extra) e mais 1.000 de Avalanche
        pagamentoCdc = contratoService.pagarParcela(cdc.getId(), new PagamentoParcelaRequest(LocalDate.of(2027, 1, 10), banco.getId(),
                new BigDecimal("100.00"), new BigDecimal("250.00")));
        lancar(LocalDate.of(2027, 1, 20), Titularidade.RAFAEL,
                new PartidaRequest(emprestimos.getId(), Natureza.D, new BigDecimal("1000.00"), cdc.getId()),
                p(banco, Natureza.C, "1000.00"));

        lancar(LocalDate.of(2027, 1, 8), Titularidade.RAFAEL, p(pensao, Natureza.D, "366.24"), p(banco, Natureza.C, "366.24"));
        Lancamento duplicado = lancar(LocalDate.of(2027, 1, 9), Titularidade.RAFAEL,
                p(pensao, Natureza.D, "366.24"), p(banco, Natureza.C, "366.24"));
        lancamentoService.estornar(duplicado.getId(), new EstornoRequest(LocalDate.of(2027, 1, 11), "Duplicado"));
        lancar(LocalDate.of(2027, 1, 12), Titularidade.RAFAEL, p(juros, Natureza.D, "12.50"), p(banco, Natureza.C, "12.50"));

        // Fora do BO e do BF: VA, contrapartida patronal e deságio de acordo
        lancar(LocalDate.of(2027, 1, 15), Titularidade.RAFAEL, p(supermercadoVa, Natureza.D, "400.00"), p(va, Natureza.C, "400.00"));
        lancar(LocalDate.of(2027, 1, 31), Titularidade.RAFAEL, p(previdencia, Natureza.D, "1086.02"),
                p(reservaPatronal, Natureza.C, "1086.02"));
        contratoService.ajustar(cooperforte.getId(), new AjusteContratoRequest(TipoAjuste.DESAGIO,
                LocalDate.of(2027, 1, 25), new BigDecimal("500.00"), null, "Acordo"));
    }

    @Test
    void previstoERealizadoPorContaNoMes() {
        List<PrevistoRealizadoLinha> l = service.porContaEMes(2027, Titularidade.RAFAEL);

        assertMes(l, "4.1.1.01", 1, "9000.00", "9000.00", "0");
        assertMes(l, "3.2.1.01", 1, "366.24", "366.24", "0"); // o estorno anula o duplicado
        assertMes(l, "3.2.1.01", 2, "366.24", "0", "-366.24");
        assertMes(l, "3.6.2.01", 1, "0", "12.50", "12.50"); // juros das parcelas ficam na conta do contrato
        assertMes(l, "2.1.1.01", 1, "450.00", "1500.00", "1050.00"); // CDC 350 + consignado 150 + Avalanche 1.000
        assertMes(l, "1.2.2.01", 1, "362.90", "362.90", "0"); // contrapartida patronal contra o PL fora
        assertThat(l).noneMatch(x -> x.codigoConta().equals("3.2.2.01") || x.codigoConta().equals("2.1.3.01"));
        assertThat(l.stream().collect(Collectors.groupingBy(PrevistoRealizadoLinha::codigoConta, Collectors.counting())))
                .allSatisfy((conta, meses) -> assertThat(meses).as(conta).isEqualTo(12L));
    }

    @Test
    void estornoDoPagamentoDeParcelaDescontaDaContaDoContrato() {
        lancamentoService.estornar(pagamentoCdc.getId(), new EstornoRequest(LocalDate.of(2027, 1, 15), "Pago em duplicidade"));

        assertMes(service.porContaEMes(2027, Titularidade.RAFAEL), "2.1.1.01", 1, "450.00", "1150.00", "700.00");
    }

    @Test
    void captacaoEResgateVaoParaEntradaDeCapital() {
        LocalDate fev = LocalDate.of(2027, 2, 3);
        lancar(fev, Titularidade.RAFAEL, p(banco, Natureza.D, "5000.00"), p(emprestimos, Natureza.C, "5000.00"));
        lancar(fev, Titularidade.RAFAEL, p(banco, Natureza.D, "300.00"), p(previdencia, Natureza.C, "300.00"));

        List<PrevistoRealizadoLinha> l = service.porContaEMes(2027, Titularidade.RAFAEL);

        PrevistoRealizadoLinha passivo = linha(l, "2.1.1.01", 2);
        assertThat(passivo.realizado()).isEqualByComparingTo("0");
        assertThat(passivo.entradaCapital()).isEqualByComparingTo("5000.00");
        assertThat(passivo.desvio()).isEqualByComparingTo(passivo.previsto().negate());
        assertThat(linha(l, "1.2.2.01", 2).entradaCapital()).isEqualByComparingTo("300.00");
        assertThat(linha(l, "1.2.2.01", 2).realizado()).isEqualByComparingTo("0");
    }

    @Test
    void consolidadoIncluiTodosOsTitulares() {
        lancar(LocalDate.of(2027, 1, 6), Titularidade.MARISA, p(banco, Natureza.D, "2600.00"), p(salarioMarisa, Natureza.C, "2600.00"));

        assertThat(service.porContaEMes(2027, Titularidade.RAFAEL)).noneMatch(x -> x.codigoConta().equals("4.1.1.02")
                && x.realizado().signum() != 0);
        assertMes(service.porContaEMes(2027, null), "4.1.1.02", 1, "2600.00", "2600.00", "0");
    }

    @Test
    void realizadoBateComOBo() {
        Conta cartao = conta("2.1.2.01", "Cartão Ourocard", null, Titularidade.COMUM);
        lancar(LocalDate.of(2027, 2, 3), Titularidade.RAFAEL, p(banco, Natureza.D, "5000.00"), p(emprestimos, Natureza.C, "5000.00"));
        lancar(LocalDate.of(2027, 2, 4), Titularidade.RAFAEL, p(banco, Natureza.D, "300.00"), p(previdencia, Natureza.C, "300.00"));
        // Compra no cartão: o crédito no passivo não entra no caixa, então não é captação
        lancar(LocalDate.of(2027, 2, 5), Titularidade.RAFAEL, p(plano, Natureza.D, "80.00"), p(cartao, Natureza.C, "80.00"));
        lancar(LocalDate.of(2027, 2, 6), Titularidade.COMUM, p(plano, Natureza.D, "40.00"), p(banco, Natureza.C, "40.00"));
        // Pagamento de parcela que perdeu o vínculo com o contrato (ex.: editado pela API)
        Lancamento semContrato = contratoService.pagarParcela(cdc.getId(), new PagamentoParcelaRequest(LocalDate.of(2027, 3, 10),
                banco.getId(), new BigDecimal("100.00"), new BigDecimal("200.00")));
        entityManager.flush();
        entityManager.createNativeQuery("update partida set contrato_id = null where lancamento_id = :id")
                .setParameter("id", semContrato.getId()).executeUpdate();
        entityManager.clear();

        for (Titularidade titular : java.util.Arrays.asList(Titularidade.RAFAEL, null)) {
            conferirComOBo(service.porContaEMes(2027, titular), boService.bo(Periodicidade.ANO, 2027, null, titular));
        }
        assertThat(service.porContaEMes(2027, null)).filteredOn(x -> x.codigoConta().equals("2.1.2.01"))
                .allMatch(x -> x.realizado().signum() == 0 && x.entradaCapital().signum() == 0);
        assertMes(service.porContaEMes(2027, Titularidade.RAFAEL), "2.1.1.01", 3, "450.00", "300.00", "-150.00"); // só o CDC é pago em março
    }

    private static void conferirComOBo(List<PrevistoRealizadoLinha> l, BoResponse bo) {

        assertThat(soma(l, "4.", false)).isEqualByComparingTo(bo("1.1", bo).add(bo("1.2", bo)).add(bo("1.3", bo)));
        assertThat(soma(l, "3.", false)).isEqualByComparingTo(bo("3.1", bo).add(bo("3.2", bo)).add(bo("3.3", bo)));
        assertThat(soma(l, "2.", false)).isEqualByComparingTo(bo("4.1", bo).add(bo("4.2", bo)));
        assertThat(soma(l, "1.2.", false)).isEqualByComparingTo(bo("4.3", bo));
        assertThat(soma(l, "", true)).isEqualByComparingTo(bo("2.1", bo).add(bo("2.2", bo)));
    }

    private static BigDecimal soma(List<PrevistoRealizadoLinha> linhas, String prefixo, boolean capital) {
        return linhas.stream().filter(x -> x.codigoConta().startsWith(prefixo))
                .map(x -> capital ? x.entradaCapital() : x.realizado()).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static BigDecimal bo(String ref, BoResponse bo) {
        return java.util.stream.Stream.concat(bo.receitas().stream().map(r -> Map.entry(r.referencia(), r.realizada())),
                        bo.despesas().stream().map(d -> Map.entry(d.referencia(), d.paga())))
                .filter(e -> e.getKey().equals(ref)).map(Map.Entry::getValue).findFirst().orElseThrow();
    }

    private static PrevistoRealizadoLinha linha(List<PrevistoRealizadoLinha> linhas, String conta, int mes) {
        return linhas.stream().filter(x -> x.codigoConta().equals(conta) && x.mes() == mes).findFirst().orElseThrow();
    }

    private static void assertMes(List<PrevistoRealizadoLinha> linhas, String conta, int mes, String previsto,
                                  String realizado, String desvio) {
        PrevistoRealizadoLinha l = linhas.stream().filter(x -> x.codigoConta().equals(conta) && x.mes() == mes)
                .findFirst().orElseThrow(() -> new AssertionError(conta + " mês " + mes));
        assertThat(l.previsto()).as(conta + " previsto").isEqualByComparingTo(previsto);
        assertThat(l.realizado()).as(conta + " realizado").isEqualByComparingTo(realizado);
        assertThat(l.desvio()).as(conta + " desvio").isEqualByComparingTo(desvio);
    }

    private ItemOrcamento item(Conta conta, String rubrica, GrupoOrcamentario grupo, Titularidade titular, String mensal) {
        return orcamentoService.novoItem(2027, conta, rubrica, null, titular, grupo,
                Collections.nCopies(12, new BigDecimal(mensal)));
    }

    private ContratoPassivo contrato(String credor, String parcela, boolean emFolha, StatusContrato status) {
        Conta conta = status == StatusContrato.ATRASADO_ACORDO ? atrasados : emprestimos;
        return contratoService.criar(new ContratoRequest(credor, null, conta.getId(), Titularidade.RAFAEL, null,
                new BigDecimal("5000.00"), new BigDecimal(parcela), 24, new BigDecimal("1.50"), JAN.withDayOfMonth(1),
                status, JAN.withDayOfMonth(1), null, null, emFolha));
    }

    private Lancamento lancar(LocalDate data, Titularidade titular, PartidaRequest... partidas) {
        return lancamentoService.criar(new LancamentoRequest(data, "Teste", titular, null, null, List.of(partidas)));
    }

    private static PartidaRequest p(Conta conta, Natureza natureza, String valor) {
        return new PartidaRequest(conta.getId(), natureza, new BigDecimal(valor));
    }

    private Conta conta(String codigo, String titulo, Regime regime, Titularidade titular) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.OPERACIONAL, regime, titular));
    }
}
