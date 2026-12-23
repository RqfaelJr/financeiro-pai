package junior.rafael.financeiro.exportacao;

import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exportacao.PacoteAuditoria.LinhaDiario;
import junior.rafael.financeiro.exportacao.PacoteAuditoria.Validacao;
import junior.rafael.financeiro.exportacao.TabelaCsv.Item;
import junior.rafael.financeiro.repository.HistoricoPeriodoRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.response.BalanceteResponse;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.response.BfResponse;
import junior.rafael.financeiro.response.BoResponse;
import junior.rafael.financeiro.response.DfcResponse;
import junior.rafael.financeiro.response.DreResponse;
import junior.rafael.financeiro.response.PeriodosResponse;
import junior.rafael.financeiro.response.PremissaProjecaoResponse;
import junior.rafael.financeiro.response.PrevistoRealizadoLinha;
import junior.rafael.financeiro.response.ProjecaoTrienalResponse;
import junior.rafael.financeiro.response.ProjecaoTrienalResponse.LinhaProjecao;
import junior.rafael.financeiro.service.BalancoFinanceiroService;
import junior.rafael.financeiro.service.BalancoOrcamentarioService;
import junior.rafael.financeiro.service.DemonstracaoFluxosCaixaService;
import junior.rafael.financeiro.service.PrevistoRealizadoService;
import junior.rafael.financeiro.service.ProjecaoTrienalService;
import junior.rafael.financeiro.service.RelatorioService;
import junior.rafael.financeiro.service.RelatorioService.Periodicidade;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Pacote de auditoria do exercício (Manual 5.4, item 6.b): os demonstrativos dos endpoints existentes, no ano inteiro,
 * com os selos de validação, o diário e o previsto × realizado por conta e mês.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PacoteAuditoriaService {

    private final RelatorioService relatorioService;
    private final BalancoOrcamentarioService boService;
    private final BalancoFinanceiroService bfService;
    private final DemonstracaoFluxosCaixaService dfcService;
    private final ProjecaoTrienalService projecaoService;
    private final PrevistoRealizadoService previstoRealizadoService;
    private final PartidaRepository partidaRepository;
    private final HistoricoPeriodoRepository historicoRepository;

    /** Titular nulo = consolidado. */
    public PacoteAuditoria pacote(int exercicio, Titularidade titular) {
        LocalDate inicio = LocalDate.of(exercicio, 1, 1);
        LocalDate fim = LocalDate.of(exercicio, 12, 31);
        BalanceteResponse balancete = relatorioService.balancete(inicio, fim, titular);
        BalancoPatrimonialResponse bp = relatorioService.balancoPatrimonial(fim, titular);
        BoResponse bo = boService.bo(Periodicidade.ANO, exercicio, null, titular);
        BfResponse bf = bfService.bf(Periodicidade.ANO, exercicio, null, titular);
        DfcResponse dfc = dfcService.dfc(Periodicidade.ANO, exercicio, null, titular);
        List<Validacao> validacoes = validacoes(exercicio, balancete, bp, bo, bf, dfc);

        return new PacoteAuditoria(exercicio, titular, LocalDateTime.now(), inicio, fim, validacoes, balancete, bp,
                relatorioService.dre(Periodicidade.ANO, exercicio, null, titular), bo, bf, dfc,
                diario(inicio, fim, titular), previstoRealizadoService.porContaEMes(exercicio, titular),
                projecaoService.projetar(exercicio, titular), fechamentos(exercicio));
    }

    /** Os 11 CSVs do pacote, na ordem do download. */
    public List<TabelaCsv> tabelas(PacoteAuditoria p) {
        return List.of(
                TabelaCsv.de("validacoes", p.validacoes(), Validacao.class),
                balancete(p.balancete()),
                bp(p.bp()),
                dre(p.dre()),
                bo(p.bo()),
                bf(p.bf()),
                dfc(p.dfc()),
                TabelaCsv.de("diario", p.diario(), LinhaDiario.class),
                TabelaCsv.de("previsto-realizado", p.previstoRealizado(), PrevistoRealizadoLinha.class),
                projecaoAfo(p.projecaoAfo()),
                TabelaCsv.de("fechamentos", p.fechamentos(), PeriodosResponse.Evento.class));
    }

    /** Um CSV do pacote, montando só o relatório de que ele depende; vazio quando o nome não existe. */
    public Optional<TabelaCsv> tabela(String nome, int exercicio, Titularidade titular) {
        LocalDate inicio = LocalDate.of(exercicio, 1, 1);
        LocalDate fim = LocalDate.of(exercicio, 12, 31);
        TabelaCsv tabela = switch (nome) {
            case "validacoes" -> TabelaCsv.de(nome, validacoes(exercicio, relatorioService.balancete(inicio, fim, titular),
                    relatorioService.balancoPatrimonial(fim, titular), boService.bo(Periodicidade.ANO, exercicio, null, titular),
                    bfService.bf(Periodicidade.ANO, exercicio, null, titular),
                    dfcService.dfc(Periodicidade.ANO, exercicio, null, titular)), Validacao.class);
            case "balancete" -> balancete(relatorioService.balancete(inicio, fim, titular));
            case "bp" -> bp(relatorioService.balancoPatrimonial(fim, titular));
            case "dre" -> dre(relatorioService.dre(Periodicidade.ANO, exercicio, null, titular));
            case "bo" -> bo(boService.bo(Periodicidade.ANO, exercicio, null, titular));
            case "bf" -> bf(bfService.bf(Periodicidade.ANO, exercicio, null, titular));
            case "dfc" -> dfc(dfcService.dfc(Periodicidade.ANO, exercicio, null, titular));
            case "diario" -> TabelaCsv.de(nome, diario(inicio, fim, titular), LinhaDiario.class);
            case "previsto-realizado" -> TabelaCsv.de(nome, previstoRealizadoService.porContaEMes(exercicio, titular),
                    PrevistoRealizadoLinha.class);
            case "projecao-afo" -> projecaoAfo(projecaoService.projetar(exercicio, titular));
            case "fechamentos" -> TabelaCsv.de(nome, fechamentos(exercicio), PeriodosResponse.Evento.class);
            default -> null;
        };
        return Optional.ofNullable(tabela);
    }

    /** Fechamentos e reaberturas do exercício, em ordem; valem para todos os titulares (o mês fecha inteiro). */
    private List<PeriodosResponse.Evento> fechamentos(int exercicio) {
        return historicoRepository.findByCompetenciaBetweenOrderByRegistradoEmAscIdAsc(LocalDate.of(exercicio, 1, 1),
                LocalDate.of(exercicio, 12, 1)).stream().map(PeriodosResponse.Evento::of).toList();
    }

    /** Selos dos demonstrativos e, por mês fechado, o protocolo vigente do fechamento (MGS v1.9, 4.2, camada 4). */
    private List<Validacao> validacoes(int exercicio, BalanceteResponse balancete, BalancoPatrimonialResponse bp,
                                       BoResponse bo, BfResponse bf, DfcResponse dfc) {
        List<Validacao> validacoes = new ArrayList<>(selos(balancete, bp, bo, bf, dfc));
        Map<String, PeriodosResponse.Evento> ultimoPorMes = new LinkedHashMap<>();
        fechamentos(exercicio).forEach(e -> ultimoPorMes.put(e.competencia(), e));
        ultimoPorMes.values().stream().filter(e -> e.protocolo() != null)
                .forEach(e -> validacoes.add(new Validacao("fechamento " + e.competencia(), e.protocolo(), true)));
        return validacoes;
    }

    private static List<Validacao> selos(BalanceteResponse balancete, BalancoPatrimonialResponse bp, BoResponse bo,
                                         BfResponse bf, DfcResponse dfc) {
        return List.of(
                new Validacao("balancete", "Débitos = Créditos", balancete.equilibrado()),
                new Validacao("bp", "EQUILIBRADO", bp.equilibrado()),
                new Validacao("bo", "BALANCEADO", bo.balanceado()),
                new Validacao("bf", "EQUILIBRADO", bf.equilibrado()),
                new Validacao("dfc", "CONCILIADO", dfc.conciliado()));
    }

    private static TabelaCsv balancete(BalanceteResponse b) {
        return TabelaCsv.deQuadros("balancete", quadros(
                "Contas", b.linhas(),
                "Totais", List.of(
                        new Item("totalDebitos", b.totalDebitos()),
                        new Item("totalCreditos", b.totalCreditos()),
                        new Item("equilibrado", b.equilibrado()))));
    }

    private static TabelaCsv bp(BalancoPatrimonialResponse bp) {
        return TabelaCsv.deQuadros("bp", quadros(
                "Ativo", bp.ativo(),
                "Passivo Circulante", bp.passivoCirculante(),
                "Passivo Não Circulante", bp.passivoNaoCirculante(),
                "Patrimônio Líquido", bp.patrimonioLiquido(),
                "Totais", List.of(
                        new Item("resultadoExerciciosAnteriores", bp.resultadoExerciciosAnteriores()),
                        new Item("resultadoExercicio", bp.resultadoExercicio()),
                        new Item("totalAtivo", bp.totalAtivo()),
                        new Item("totalPassivoCirculante", bp.totalPassivoCirculante()),
                        new Item("totalPassivoNaoCirculante", bp.totalPassivoNaoCirculante()),
                        new Item("totalPassivo", bp.totalPassivo()),
                        new Item("totalPatrimonioLiquido", bp.totalPatrimonioLiquido()),
                        new Item("totalPassivoEPatrimonioLiquido", bp.totalPassivoEPatrimonioLiquido()),
                        new Item("equilibrado", bp.equilibrado()))));
    }

    private static TabelaCsv dre(DreResponse dre) {
        return TabelaCsv.deQuadros("dre", quadros(
                "Linhas", dre.linhas(),
                "Totais", List.of(
                        new Item("totalReceitas", dre.totalReceitas()),
                        new Item("totalDespesas", dre.totalDespesas()),
                        new Item("resultado", dre.resultado()),
                        new Item("totalReceitasAcumulado", dre.totalReceitasAcumulado()),
                        new Item("totalDespesasAcumulado", dre.totalDespesasAcumulado()),
                        new Item("resultadoAcumulado", dre.resultadoAcumulado()))));
    }

    private static TabelaCsv bo(BoResponse bo) {
        return TabelaCsv.deQuadros("bo", quadros(
                "Receitas", bo.receitas(),
                "Total Receitas", List.of(bo.totalReceitas(), bo.deficit(), bo.totalGeralReceitas()),
                "Despesas", bo.despesas(),
                "Total Despesas", List.of(bo.totalDespesas(), bo.superavit(), bo.totalGeralDespesas()),
                "Indicadores", comSelo(TabelaCsv.itens(bo.indicadores()), "balanceado", bo.balanceado())));
    }

    private static TabelaCsv bf(BfResponse bf) {
        return TabelaCsv.deQuadros("bf", quadros(
                "Ingressos", bf.ingressos(),
                "Total Ingressos", List.of(bf.totalIngressos()),
                "Dispêndios", bf.dispendios(),
                "Total Dispêndios", List.of(bf.totalDispendios()),
                "Indicadores", comSelo(TabelaCsv.itens(bf.indicadores()), "equilibrado", bf.equilibrado())));
    }

    private static TabelaCsv dfc(DfcResponse dfc) {
        return TabelaCsv.deQuadros("dfc", quadros(
                "Operacional", dfc.operacionais(),
                "Investimento", dfc.investimento(),
                "Financiamento", dfc.financiamento(),
                "Outros", dfc.outros(),
                "Conciliação", dfc.conciliacao(),
                "Indicadores", comSelo(TabelaCsv.itens(dfc.indicadores()), "conciliado", dfc.conciliado())));
    }

    /** CSVs num ZIP, um arquivo {@code <nome>.csv} por tabela. */
    public byte[] zip(List<TabelaCsv> tabelas) {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(bytes, StandardCharsets.UTF_8)) {
            for (TabelaCsv t : tabelas) {
                zip.putNextEntry(new ZipEntry(t.nome() + ".csv"));
                zip.write(t.csv().getBytes(StandardCharsets.UTF_8));
                zip.closeEntry();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return bytes.toByteArray();
    }

    /** Projeção AFO achatada, com uma coluna por ano (ex.: a2027, a2028, a2029). */
    private static TabelaCsv projecaoAfo(ProjecaoTrienalResponse a) {
        List<String> colunas = new ArrayList<>(List.of("bloco", "codigoConta", "rubrica", "titularidade"));
        a.anos().forEach(ano -> colunas.add("a" + ano));
        colunas.add("acumulado");
        List<List<Object>> linhas = new ArrayList<>();
        PremissaProjecaoResponse pr = a.premissas();
        linhas.add(avulsa("Premissas", "taxaReceitas", pr.taxaReceitas()));
        linhas.add(avulsa("Premissas", "taxaDespesas", pr.taxaDespesas()));
        linhas.add(avulsa("Premissas", "amortizacaoExtraAnual", pr.amortizacaoExtraAnual()));
        linhas.add(avulsa("Premissas", "gravada", pr.gravada()));
        a.receitas().forEach(l -> linhas.add(afo("Receitas", l)));
        linhas.add(afo("Receitas", a.totalReceitas()));
        a.despesas().forEach(l -> linhas.add(afo("Despesas", l)));
        linhas.add(afo("Despesas", a.totalDespesas()));
        a.parcelas().forEach(l -> linhas.add(afo("Parcelas", l)));
        linhas.add(afo("Parcelas", a.totalParcelas()));
        for (LinhaProjecao l : List.of(a.amortizacaoExtra(), a.totalSaidas(), a.resultado(), a.necessidadeMensal(),
                a.comprometimento())) {
            linhas.add(afo("Consolidação", l));
        }
        linhas.add(avulsa("Consolidação", "diagnostico", a.diagnostico()));
        return new TabelaCsv("projecao-afo", colunas, linhas);
    }

    /** Premissa ou diagnóstico: o valor vai na coluna do primeiro ano. */
    private static List<Object> avulsa(String bloco, String rubrica, Object valor) {
        return Arrays.asList(bloco, null, rubrica, null, valor, null, null, null);
    }

    private static List<Object> afo(String bloco, LinhaProjecao l) {
        return Arrays.asList(bloco, l.codigoConta(), l.rubrica(), l.titularidade(), l.valores().get(0), l.valores().get(1),
                l.valores().get(2), l.acumulado());
    }

    private static List<Item> comSelo(List<Item> itens, String selo, boolean ok) {
        List<Item> todos = new ArrayList<>(itens);
        todos.add(new Item(selo, ok));
        return todos;
    }

    /** Pares (nome do quadro, linhas), na ordem dada. */
    private static Map<String, List<? extends Record>> quadros(Object... pares) {
        Map<String, List<? extends Record>> m = new LinkedHashMap<>();
        for (int i = 0; i < pares.length; i += 2) {
            @SuppressWarnings("unchecked")
            List<? extends Record> linhas = (List<? extends Record>) pares[i + 1];
            m.put((String) pares[i], linhas);
        }
        return m;
    }

    /** Uma linha por partida, por data, lançamento e partida. */
    private List<LinhaDiario> diario(LocalDate inicio, LocalDate fim, Titularidade titular) {
        List<Titularidade> titulares = titular == null ? Arrays.asList(Titularidade.values()) : List.of(titular);
        return partidaRepository.doPeriodo(inicio, fim, titulares).stream()
                .sorted(Comparator.comparing((Partida p) -> p.getLancamento().getData())
                        .thenComparing(p -> p.getLancamento().getId()).thenComparing(Partida::getId))
                .map(p -> {
                    Lancamento l = p.getLancamento();
                    return new LinhaDiario(l.getId(), l.getData(), l.getHistorico(), l.getTitularidade(), l.getOrigem(),
                            l.getEstornoDe() == null ? null : l.getEstornoDe().getId(), p.getConta().getCodigo(),
                            p.getConta().getTitulo(), p.getNatureza(), p.getValor(),
                            p.getContrato() == null ? null : p.getContrato().getId());
                })
                .toList();
    }
}
