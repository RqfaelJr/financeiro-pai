package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.NaturezaConta;
import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RecursoNaoEncontradoException;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.response.BalanceteResponse;
import junior.rafael.financeiro.response.BalanceteResponse.LinhaBalancete;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse;
import junior.rafael.financeiro.response.BalancoPatrimonialResponse.LinhaBalanco;
import junior.rafael.financeiro.response.RazaoResponse;
import junior.rafael.financeiro.response.RazaoResponse.LinhaRazao;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Balancete, Razão e Balanço Patrimonial. Titularidade nula = consolidado; como todo lançamento é
 * equilibrado, cada visão por titular também fecha.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RelatorioService {

    private static final LocalDate INICIO_DOS_TEMPOS = LocalDate.of(1900, 1, 1);

    private final ContaRepository contaRepository;
    private final PartidaRepository partidaRepository;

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
        List<LinhaBalanco> passivo = new ArrayList<>(linhasBalanco(contas, ate, "2.1"));
        passivo.addAll(linhasBalanco(contas, ate, "2.2"));
        List<LinhaBalanco> pl = linhasBalanco(contas, ate, "2.3");

        BigDecimal totalAtivo = ate.daArvore("1").saldo(NaturezaConta.DEVEDORA);
        BigDecimal totalPassivo = ate.daArvore("2.1").saldo(NaturezaConta.CREDORA)
                .add(ate.daArvore("2.2").saldo(NaturezaConta.CREDORA));
        BigDecimal resultadoAnterior = resultado(anteriores);
        BigDecimal resultadoExercicio = resultado(exercicio);
        BigDecimal totalPl = ate.daArvore("2.3").saldo(NaturezaConta.CREDORA).add(resultadoAnterior).add(resultadoExercicio);

        return new BalancoPatrimonialResponse(data, titularidade, ativo, passivo, pl, resultadoAnterior, resultadoExercicio,
                totalAtivo, totalPassivo, totalPl, totalPassivo.add(totalPl), totalAtivo.compareTo(totalPassivo.add(totalPl)) == 0);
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
