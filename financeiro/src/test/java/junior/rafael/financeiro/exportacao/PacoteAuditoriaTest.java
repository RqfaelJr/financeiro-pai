package junior.rafael.financeiro.exportacao;

import junior.rafael.financeiro.IntegrationTest;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.request.ContaRequest;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import junior.rafael.financeiro.service.AberturaService;
import junior.rafael.financeiro.service.ContaService;
import junior.rafael.financeiro.service.LancamentoService;
import junior.rafael.financeiro.service.OrcamentoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import java.io.ByteArrayInputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collections;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/** Pacote de auditoria (Manual 5.4, item 6.b): demonstrativos do exercício com validações, diário e previsto × realizado. */
@IntegrationTest
@AutoConfigureMockMvc
class PacoteAuditoriaTest {

    @Autowired
    PacoteAuditoriaService service;
    @Autowired
    ContaService contaService;
    @Autowired
    LancamentoService lancamentoService;
    @Autowired
    AberturaService aberturaService;
    @Autowired
    OrcamentoService orcamentoService;
    @Autowired
    MockMvc mvc;

    @BeforeEach
    void janeiro() {
        Conta banco = conta("1.1.1.01", "Banco do Brasil", Titularidade.COMUM);
        Conta salario = conta("4.1.1.01", "Salários — Rafael", Titularidade.RAFAEL);
        Conta pensao = conta("3.2.1.01", "Pensões Fixas Obrigatórias", Titularidade.RAFAEL);
        aberturaService.definirSaldoInicial(banco.getId(), Titularidade.RAFAEL, new BigDecimal("1000.00"));
        orcamentoService.novoItem(2027, pensao, "Pensão Ana", null, Titularidade.RAFAEL, GrupoOrcamentario.DESPESA_FIXA_SAUDE,
                Collections.nCopies(12, new BigDecimal("366.24")));
        lancar(LocalDate.of(2027, 1, 5), "Salário", p(banco, Natureza.D, "5000.00"), p(salario, Natureza.C, "5000.00"));
        lancar(LocalDate.of(2027, 1, 9), "-Tarifa pacote", p(pensao, Natureza.D, "1.00"), p(banco, Natureza.C, "1.00"));
        lancar(LocalDate.of(2027, 1, 8), "Pensão; Ana \"regular\"", p(pensao, Natureza.D, "366.24"), p(banco, Natureza.C, "366.24"));
    }

    @Test
    void pacoteReuneOsDemonstrativosComAsValidacoes() {
        PacoteAuditoria p = service.pacote(2027, null);

        assertThat(p.inicio()).isEqualTo(LocalDate.of(2027, 1, 1));
        assertThat(p.fim()).isEqualTo(LocalDate.of(2027, 12, 31));
        assertThat(p.validacoes()).hasSize(5).allMatch(PacoteAuditoria.Validacao::ok);
        assertThat(p.validacoes()).extracting(PacoteAuditoria.Validacao::relatorio)
                .containsExactly("balancete", "bp", "bo", "bf", "dfc");
        assertThat(p.bp().data()).isEqualTo(LocalDate.of(2027, 12, 31));
        assertThat(List.of(p.bo().periodicidade(), p.bf().periodicidade(), p.dfc().periodicidade(), p.dre().periodicidade()))
                .containsOnly("ANO");
        assertThat(p.diario()).hasSize(8);
        assertThat(p.diario().get(0).origem()).isEqualTo(OrigemLancamento.ABERTURA);
        assertThat(p.diario()).anyMatch(d -> d.codigoConta().equals("3.2.1.01") && d.natureza() == Natureza.D
                && d.valor().compareTo(new BigDecimal("366.24")) == 0);
        assertThat(p.previstoRealizado()).isNotEmpty();
        assertThat(p.projecaoAfo().anos()).containsExactly(2027, 2028, 2029);
    }

    @Test
    void exercicioSemMovimentoGeraPacoteVazioEValido() {
        PacoteAuditoria p = service.pacote(2031, null);

        assertThat(p.diario()).isEmpty();
        assertThat(p.previstoRealizado()).isEmpty();
        assertThat(p.validacoes()).allMatch(PacoteAuditoria.Validacao::ok);
    }

    @Test
    void endpointDoPacote() throws Exception {
        mvc.perform(get("/api/v1/exportacao/pacote-auditoria").param("exercicio", "2027").param("titularidade", "CONSOLIDADO"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.validacoes.length()").value(5))
                .andExpect(jsonPath("$.bp.equilibrado").value(true));
    }

    @Test
    void csvUsaPontoEVirgulaVirgulaDecimalEAspas() {
        List<TabelaCsv> tabelas = service.tabelas(service.pacote(2027, null));

        assertThat(tabelas).extracting(TabelaCsv::nome).containsExactly("validacoes", "balancete", "bp", "dre", "bo", "bf",
                "dfc", "diario", "previsto-realizado", "projecao-afo", "fechamentos");
        String diario = tabela(tabelas, "diario").csv();
        assertThat(diario).startsWith("\uFEFFlancamentoId;data;historico;titularidade;origem;estornoDeId;codigoConta;"
                + "tituloConta;natureza;valor;contratoId\r\n");
        assertThat(diario).contains("\"Pensão; Ana \"\"regular\"\"\"").contains(";366,24;").contains(";2027-01-08;");
        assertThat(diario).contains(";'-Tarifa pacote;"); // o Excel leria como f\u00F3rmula sem o ap\u00F3strofo
        assertThat(tabela(tabelas, "previsto-realizado").csv()).contains(";-366,24").doesNotContain("'-366");
        String balancete = tabela(tabelas, "balancete").csv();
        assertThat(balancete).startsWith("\uFEFFquadro;codigo;titulo;tipo;nivel;saldoAnterior;debitos;creditos;saldoFinal;valor\r\n");
        assertThat(balancete).contains("Totais;;totalDebitos;").contains("Totais;;equilibrado;;;;;;;true\r\n");
        assertThat(tabela(tabelas, "bp").csv()).contains("totalPassivoCirculante").contains("totalPassivoNaoCirculante");
        assertThat(tabela(tabelas, "bo").csv()).startsWith("\uFEFFquadro;referencia;codigoConta;titulo;nivel;");
    }

    @Test
    void endpointsCsvEZip() throws Exception {
        mvc.perform(get("/api/v1/exportacao/pacote-auditoria/bo.csv").param("exercicio", "2027"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type", org.hamcrest.Matchers.startsWith("text/csv")))
                .andExpect(header().string("Content-Disposition", org.hamcrest.Matchers.containsString("bo-2027.csv")));
        mvc.perform(get("/api/v1/exportacao/pacote-auditoria/inexistente.csv").param("exercicio", "2027"))
                .andExpect(status().isNotFound());
        byte[] zip = mvc.perform(get("/api/v1/exportacao/pacote-auditoria.zip").param("exercicio", "2027"))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsByteArray();
        List<String> nomes = new ArrayList<>();
        try (ZipInputStream in = new ZipInputStream(new ByteArrayInputStream(zip))) {
            for (ZipEntry e = in.getNextEntry(); e != null; e = in.getNextEntry()) {
                nomes.add(e.getName());
            }
        }
        assertThat(nomes).hasSize(11).first().isEqualTo("validacoes.csv");
    }

    @Test
    void csvsDeExercicioVazioSaemSoComCabecalho() {
        List<TabelaCsv> tabelas = service.tabelas(service.pacote(2031, null));

        assertThat(tabelas).hasSize(11);
        for (String nome : List.of("diario", "previsto-realizado", "fechamentos")) {
            assertThat(tabela(tabelas, nome).csv().split("\r\n")).as(nome).hasSize(1);
        }
    }

    @Test
    void projecaoAfoUsaOsAnosNasColunasEOCsvAvulsoSaiSoComASuaParte() {
        String afo = service.tabela("projecao-afo", 2027, null).orElseThrow().csv();

        assertThat(afo).startsWith("﻿bloco;codigoConta;rubrica;titularidade;a2027;a2028;a2029;acumulado\r\n");
        assertThat(service.tabela("inexistente", 2027, null)).isEmpty();
    }

    @Test
    void csvAvulsoEhIgualAoDoZipParaTodosOsArquivos() {
        for (TabelaCsv t : service.tabelas(service.pacote(2027, null))) {
            assertThat(service.tabela(t.nome(), 2027, null).orElseThrow().csv()).as(t.nome()).isEqualTo(t.csv());
        }
    }

    @Test
    void jsonComDownloadVemComoAnexo() throws Exception {
        mvc.perform(get("/api/v1/exportacao/pacote-auditoria").param("exercicio", "2027").param("download", "true"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("pacote-auditoria-2027.json")));
    }

    record ComLista(String nome, List<String> itens) {
    }

    @Test
    void celulaComListaFalha() {
        TabelaCsv t = TabelaCsv.de("x", List.of(new ComLista("a", List.of("b"))), ComLista.class);

        assertThatThrownBy(t::csv).isInstanceOf(IllegalArgumentException.class);
    }

    private static TabelaCsv tabela(List<TabelaCsv> tabelas, String nome) {
        return tabelas.stream().filter(t -> t.nome().equals(nome)).findFirst().orElseThrow();
    }

    private void lancar(LocalDate data, String historico, PartidaRequest... partidas) {
        lancamentoService.criar(new LancamentoRequest(data, historico, Titularidade.RAFAEL, null, null, List.of(partidas)));
    }

    private static PartidaRequest p(Conta conta, Natureza natureza, String valor) {
        return new PartidaRequest(conta.getId(), natureza, new BigDecimal(valor));
    }

    private Conta conta(String codigo, String titulo, Titularidade titular) {
        return contaService.criar(new ContaRequest(codigo, titulo, ClassificacaoDfc.OPERACIONAL, null, titular));
    }
}
