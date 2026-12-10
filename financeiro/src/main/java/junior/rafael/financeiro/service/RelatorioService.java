package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.NaturezaConta;
import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RecursoNaoEncontradoException;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.response.BalanceteResponse;
import junior.rafael.financeiro.response.BalanceteResponse.LinhaBalancete;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse.LinhaBalanco;
import junior.rafael.financeiro.response.DreResponse;
import junior.rafael.financeiro.response.RazaoResponse;
import junior.rafael.financeiro.response.RazaoResponse.LinhaRazao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Balancete, Razão, Balanço Patrimonial e DRE. Titularidade nula = consolidado; como todo lançamento é
 * equilibrado, cada visão por titular também fecha.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RelatorioService {

    private static final LocalDate INICIO_DOS_TEMPOS = LocalDate.of(1900, 1, 1);
    private static final String CARTOES = "2.1.2.";

    private final ContaRepository contaRepository;
    private final PartidaRepository partidaRepository;
    private final ContratoPassivoRepository contratoRepository;

    public BalanceteResponse balancete(LocalDate inicio, LocalDate fim, Titularidade titularidade) {
        Movimentos anterior = movimentos(INICIO_DOS_TEMPOS, inicio.minusDays(1), titularidade);
        Movimentos periodo = movimentos(inicio, fim, titularidade);

        List<LinhaBalancete> linhas = contaRepository.findAllByOrderByCodigo().stream()
                .map(c -> {
                    Mov ant = anterior.daArvore(c.getCodigo());
                    Mov mov = periodo.daArvore(c.getCodigo());
                    BigDecimal saldoAnterior = ant.saldo(c.getNatureza());
                    return new LinhaBalancete(c.getCodigo(), c.getTitulo(), c.getTipo(), nivel(c), saldoAnterior,
                            mov.debitos(), mov.creditos(), saldoAnterior.add(mov.saldo(c.getNatureza())));
                })
                .toList();

        Mov total = periodo.total();
        return new BalanceteResponse(inicio, fim, titularidade, linhas, total.debitos(), total.creditos(),
                total.debitos().compareTo(total.creditos()) == 0);
    }

    public RazaoResponse razao(String codigo, LocalDate inicio, LocalDate fim, Titularidade titularidade) {
        Conta conta = contaRepository.findByCodigo(codigo)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta " + codigo + " não encontrada"));
        NaturezaConta natureza = conta.getNatureza();
        BigDecimal saldo = movimentos(INICIO_DOS_TEMPOS, inicio.minusDays(1), titularidade).daArvore(codigo).saldo(natureza);
        BigDecimal saldoInicial = saldo;

        List<LinhaRazao> linhas = new ArrayList<>();
        for (Partida p : partidaRepository.razao(codigo, codigo + ".%", inicio, fim, titularidades(titularidade))) {
            BigDecimal efeito = Mov.de(p.getNatureza(), p.getValor()).saldo(natureza);
            saldo = saldo.add(efeito);
            linhas.add(new LinhaRazao(p.getLancamento().getData(), p.getLancamento().getId(), p.getLancamento().getHistorico(),
                    p.getLancamento().getTitularidade(), contrapartida(p), p.getNatureza(), p.getValor(), saldo));
        }
        return new RazaoResponse(codigo, conta.getTitulo(), inicio, fim, titularidade, saldoInicial, linhas, saldo);
    }

    public BalancoPatrimonialResponse balancoPatrimonial(LocalDate data, Titularidade titularidade) {
        Movimentos ate = movimentos(INICIO_DOS_TEMPOS, data, titularidade);
        LocalDate inicioExercicio = data.withDayOfYear(1);
        Movimentos anteriores = movimentos(INICIO_DOS_TEMPOS, inicioExercicio.minusDays(1), titularidade);
        Movimentos exercicio = movimentos(inicioExercicio, data, titularidade);

        List<Conta> contas = contaRepository.findAllByOrderByCodigo();
        List<LinhaBalanco> ativo = linhasBalanco(contas, ate, "1");
        List<LinhaBalanco> pl = linhasBalanco(contas, ate, "2.3");

        // Circulante x Não Circulante sai do cronograma dos contratos, não da conta (Manual, Seção 5.4 e Nota 6)
        Map<String, BigDecimal> longoPrazo = longoPrazoPorConta(data, titularidade);
        List<LinhaBalanco> circulante = new ArrayList<>();
        List<LinhaBalanco> naoCirculante = new ArrayList<>();
        for (Conta c : contas) {
            if (c.getTipo() != TipoConta.ANALITICA || !c.isPassivoExigivel()) {
                continue;
            }
            BigDecimal saldo = ate.daArvore(c.getCodigo()).saldo(NaturezaConta.CREDORA);
            BigDecimal longo = longoPrazo.getOrDefault(c.getCodigo(), BigDecimal.ZERO).max(BigDecimal.ZERO).min(saldo.max(BigDecimal.ZERO));
            BigDecimal curto = saldo.subtract(longo);
            boolean daConta22 = c.getCodigo().startsWith("2.2.");
            if (curto.signum() != 0) {
                circulante.add(new LinhaBalanco(c.getCodigo(), c.getTitulo() + (daConta22 ? " — parcela de curto prazo" : ""),
                        TipoConta.ANALITICA, nivel(c), curto));
            }
            if (longo.signum() != 0) {
                naoCirculante.add(new LinhaBalanco(c.getCodigo(), c.getTitulo() + (daConta22 ? "" : " — parcela de longo prazo"),
                        TipoConta.ANALITICA, nivel(c), longo));
            }
        }

        BigDecimal totalAtivo = ate.daArvore("1").saldo(NaturezaConta.DEVEDORA);
        BigDecimal totalCirculante = soma(circulante);
        BigDecimal totalNaoCirculante = soma(naoCirculante);
        BigDecimal totalPassivo = totalCirculante.add(totalNaoCirculante);
        BigDecimal resultadoAnterior = resultado(anteriores);
        BigDecimal resultadoExercicio = resultado(exercicio);
        BigDecimal totalPl = ate.daArvore("2.3").saldo(NaturezaConta.CREDORA).add(resultadoAnterior).add(resultadoExercicio);

        return new BalancoPatrimonialResponse(data, titularidade, ativo, circulante, naoCirculante, pl, resultadoAnterior,
                resultadoExercicio, totalAtivo, totalCirculante, totalNaoCirculante, totalPassivo, totalPl,
                totalPassivo.add(totalPl), totalAtivo.compareTo(totalPassivo.add(totalPl)) == 0);
    }

    public enum Periodicidade { MES, TRIMESTRE, ANO }

    /**
     * DRE (Manual 5.4, item 5): 1 Receitas (classe 4) e 2 Despesas (classe 3). A referência do grupo segue o código
     * contábil (4.2 é sempre 1.2) e a da conta, a ordem dela no grupo; linhas sem valor no período nem no ano somem.
     */
    public DreResponse dre(Periodicidade periodicidade, int ano, Integer periodo, Titularidade titularidade) {
        LocalDate inicio;
        LocalDate fim;
        switch (periodicidade) {
            case MES -> {
                exigirPeriodo(periodo, 12, "mês");
                inicio = LocalDate.of(ano, periodo, 1);
                fim = YearMonth.of(ano, periodo).atEndOfMonth();
            }
            case TRIMESTRE -> {
                exigirPeriodo(periodo, 4, "trimestre");
                inicio = LocalDate.of(ano, (periodo - 1) * 3 + 1, 1);
                fim = YearMonth.of(ano, periodo * 3).atEndOfMonth();
            }
            default -> {
                inicio = LocalDate.of(ano, 1, 1);
                fim = LocalDate.of(ano, 12, 31);
            }
        }
        Movimentos doPeriodo = movimentos(inicio, fim, titularidade);
        Movimentos doAno = movimentos(LocalDate.of(ano, 1, 1), fim, titularidade);
        List<Conta> contas = contaRepository.findAllByOrderByCodigo();

        List<DreResponse.LinhaDre> linhas = new ArrayList<>();
        secaoDre(linhas, "1", "4", "RECEITAS (VPA)", contas, doPeriodo, doAno);
        secaoDre(linhas, "2", "3", "DESPESAS (VPD)", contas, doPeriodo, doAno);

        BigDecimal receitas = doPeriodo.daArvore("4").saldo(NaturezaConta.CREDORA);
        BigDecimal despesas = doPeriodo.daArvore("3").saldo(NaturezaConta.DEVEDORA);
        BigDecimal receitasAno = doAno.daArvore("4").saldo(NaturezaConta.CREDORA);
        BigDecimal despesasAno = doAno.daArvore("3").saldo(NaturezaConta.DEVEDORA);
        return new DreResponse(periodicidade.name(), ano, periodicidade == Periodicidade.ANO ? null : periodo, inicio, fim,
                titularidade, linhas, receitas, despesas, receitas.subtract(despesas),
                receitasAno, despesasAno, receitasAno.subtract(despesasAno));
    }

    private static void secaoDre(List<DreResponse.LinhaDre> linhas, String referencia, String classe, String titulo,
                                 List<Conta> contas, Movimentos doPeriodo, Movimentos doAno) {
        NaturezaConta natureza = NaturezaConta.daClasse(classe);
        List<DreResponse.LinhaDre> daSecao = new ArrayList<>();
        for (Conta grupo : contas) {
            if (nivel(grupo) != 2 || !grupo.getCodigo().startsWith(classe + ".")) {
                continue;
            }
            String refGrupo = referencia + "." + grupo.getCodigo().split("\\.")[1];
            List<DreResponse.LinhaDre> doGrupo = new ArrayList<>();
            int ordem = 0;
            for (Conta conta : contas) {
                if (conta.getTipo() != TipoConta.ANALITICA || !conta.getCodigo().startsWith(grupo.getCodigo() + ".")) {
                    continue;
                }
                ordem++;
                DreResponse.LinhaDre linha = linhaDre(refGrupo + "." + ordem, conta.getCodigo(), conta.getTitulo(), 3,
                        natureza, doPeriodo, doAno);
                if (linha != null) {
                    doGrupo.add(linha);
                }
            }
            if (!doGrupo.isEmpty()) {
                daSecao.add(linhaDre(refGrupo, grupo.getCodigo(), grupo.getTitulo(), 2, natureza, doPeriodo, doAno));
                daSecao.addAll(doGrupo);
            }
        }
        if (!daSecao.isEmpty()) {
            linhas.add(new DreResponse.LinhaDre(referencia, classe, titulo, 1,
                    doPeriodo.daArvore(classe).saldo(natureza), doAno.daArvore(classe).saldo(natureza)));
            linhas.addAll(daSecao);
        }
    }

    /** Nula quando não há valor nem no período nem no ano. */
    private static DreResponse.LinhaDre linhaDre(String referencia, String codigo, String titulo, int nivel,
                                                 NaturezaConta natureza, Movimentos doPeriodo, Movimentos doAno) {
        BigDecimal valor = doPeriodo.daArvore(codigo).saldo(natureza);
        BigDecimal acumulado = doAno.daArvore(codigo).saldo(natureza);
        if (valor.signum() == 0 && acumulado.signum() == 0) {
            return null;
        }
        return new DreResponse.LinhaDre(referencia, codigo, titulo, nivel, valor, acumulado);
    }

    private static void exigirPeriodo(Integer periodo, int maximo, String nome) {
        if (periodo == null || periodo < 1 || periodo > maximo) {
            throw new RegraContabilException("PERIODO_INVALIDO", "Informe o " + nome + " entre 1 e " + maximo);
        }
    }

    /** Parte de longo prazo dos contratos, somada por conta: saldo − parcelas que vencem nos 12 meses seguintes. */
    private Map<String, BigDecimal> longoPrazoPorConta(LocalDate data, Titularidade titularidade) {
        List<Titularidade> titulares = titularidades(titularidade);
        Map<String, BigDecimal> longoPrazo = new HashMap<>();
        for (ContratoPassivo contrato : contratoRepository.findAll()) {
            BigDecimal saldo = saldoDoContrato(contrato, data, titulares);
            BigDecimal longo = saldo.subtract(curtoPrazo(contrato, data, saldo));
            longoPrazo.merge(contrato.getConta().getCodigo(), longo, BigDecimal::add);
        }
        return longoPrazo;
    }

    private BigDecimal saldoDoContrato(ContratoPassivo contrato, LocalDate data, List<Titularidade> titulares) {
        boolean aberturaNaVisao = titulares.contains(contrato.getTitularidade()) && !data.isBefore(ContratoService.DATA_CARGA);
        BigDecimal inicial = aberturaNaVisao ? contrato.getSaldoDevedorInicial() : BigDecimal.ZERO;
        return inicial.add(partidaRepository.creditosMenosDebitosAte(contrato, Natureza.D, data, titulares));
    }

    /**
     * Cartões e dívidas em atraso vencem inteiros no curto prazo. Os demais: min(saldo, parcelas dos próximos
     * 12 meses × parcela), contando só os meses a partir do início da carência.
     */
    private BigDecimal curtoPrazo(ContratoPassivo contrato, LocalDate data, BigDecimal saldo) {
        if (saldo.signum() <= 0 || contrato.getStatus() == StatusContrato.ATRASADO_ACORDO
                || contrato.getConta().getCodigo().startsWith(CARTOES)) {
            return saldo;
        }
        BigDecimal parcela = contrato.getValorParcela() == null ? BigDecimal.ZERO : contrato.getValorParcela();
        long restantes = (contrato.getParcelasAVencer() == null ? 0 : contrato.getParcelasAVencer())
                + partidaRepository.lancamentosDepoisDe(contrato, OrigemLancamento.PAGAMENTO_PARCELA, data);
        long meses = 12;
        if (contrato.getInicioCarencia() != null && contrato.getInicioCarencia().isAfter(data)) {
            meses = Math.max(0, 12 - ChronoUnit.MONTHS.between(YearMonth.from(data), YearMonth.from(contrato.getInicioCarencia())));
        }
        return parcela.multiply(BigDecimal.valueOf(Math.min(restantes, meses))).min(saldo);
    }

    private static BigDecimal soma(List<LinhaBalanco> linhas) {
        return linhas.stream().map(LinhaBalanco::valor).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** VPA (classe 4) − VPD (classe 3). */
    private static BigDecimal resultado(Movimentos m) {
        return m.daArvore("4").saldo(NaturezaConta.CREDORA).subtract(m.daArvore("3").saldo(NaturezaConta.DEVEDORA));
    }

    private static List<LinhaBalanco> linhasBalanco(List<Conta> contas, Movimentos m, String raiz) {
        return contas.stream()
                .filter(c -> c.getCodigo().equals(raiz) || c.getCodigo().startsWith(raiz + "."))
                .map(c -> new LinhaBalanco(c.getCodigo(), c.getTitulo(), c.getTipo(), nivel(c),
                        m.daArvore(c.getCodigo()).saldo(c.getNatureza())))
                .filter(l -> l.valor().signum() != 0)
                .toList();
    }

    private static String contrapartida(Partida p) {
        List<Partida> outroLado = p.getLancamento().getPartidas().stream()
                .filter(o -> o.getNatureza() != p.getNatureza())
                .toList();
        if (outroLado.size() == 1) {
            return outroLado.get(0).getConta().getCodigo() + " " + outroLado.get(0).getConta().getTitulo();
        }
        return "Diversas (" + outroLado.size() + " contas)";
    }

    private Movimentos movimentos(LocalDate inicio, LocalDate fim, Titularidade titularidade) {
        Map<String, Mov> porConta = new HashMap<>();
        for (Object[] linha : partidaRepository.movimentos(inicio, fim, titularidades(titularidade))) {
            String codigo = (String) linha[0];
            porConta.merge(codigo, Mov.de((Natureza) linha[1], (BigDecimal) linha[2]), Mov::mais);
        }
        return new Movimentos(porConta);
    }

    private static List<Titularidade> titularidades(Titularidade titularidade) {
        return titularidade == null ? Arrays.asList(Titularidade.values()) : List.of(titularidade);
    }

    private static int nivel(Conta conta) {
        return conta.getCodigo().split("\\.").length;
    }

    private record Movimentos(Map<String, Mov> porConta) {

        /** Soma da conta e de todas as contas abaixo dela. */
        Mov daArvore(String codigo) {
            return porConta.entrySet().stream()
                    .filter(e -> e.getKey().equals(codigo) || e.getKey().startsWith(codigo + "."))
                    .map(Map.Entry::getValue)
                    .reduce(Mov.ZERO, Mov::mais);
        }

        Mov total() {
            return porConta.values().stream().reduce(Mov.ZERO, Mov::mais);
        }
    }

    private record Mov(BigDecimal debitos, BigDecimal creditos) {

        static final Mov ZERO = new Mov(BigDecimal.ZERO, BigDecimal.ZERO);

        static Mov de(Natureza natureza, BigDecimal valor) {
            return natureza == Natureza.D ? new Mov(valor, BigDecimal.ZERO) : new Mov(BigDecimal.ZERO, valor);
        }

        Mov mais(Mov outro) {
            return new Mov(debitos.add(outro.debitos), creditos.add(outro.creditos));
        }

        BigDecimal saldo(NaturezaConta natureza) {
            return natureza == NaturezaConta.DEVEDORA ? debitos.subtract(creditos) : creditos.subtract(debitos);
        }
    }
}
