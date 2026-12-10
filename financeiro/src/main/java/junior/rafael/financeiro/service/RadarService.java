package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.response.ItemOrcamentoResponse;
import junior.rafael.financeiro.response.OrcamentoResponse;
import junior.rafael.financeiro.response.RadarResponse;
import junior.rafael.financeiro.response.RadarResponse.MesRadar;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Radar de cortes (Manual 5.4, item 2, e 5.1): caixa livre (1.1.1.x, sem o VA) projetado no mês M e nos dois
 * seguintes. No mês M vale, por conta e por contrato, o maior entre previsto e realizado; em M+1 e M+2, o previsto.
 * Parte do saldo no início de M, para que o já realizado não seja contado duas vezes.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RadarService {

    static final String MAIOR = "MAIOR_ENTRE_PREVISTO_E_REALIZADO";
    static final String PREVISTO = "PREVISTO";
    private static final Set<OrigemLancamento> FORA_DO_REALIZADO = Set.of(OrigemLancamento.ABERTURA, OrigemLancamento.PAGAMENTO_PARCELA);

    private final OrcamentoService orcamentoService;
    private final ContratoService contratoService;
    private final ContaRepository contaRepository;
    private final ContratoPassivoRepository contratoRepository;
    private final PartidaRepository partidaRepository;

    public RadarResponse radar(LocalDate data) {
        YearMonth m = YearMonth.from(data);
        Map<String, Conta> contas = contaRepository.findAll().stream().collect(Collectors.toMap(Conta::getCodigo, Function.identity()));
        Map<Integer, OrcamentoResponse> grades = new HashMap<>();
        List<String> avisos = new ArrayList<>();

        BigDecimal saldo = partidaRepository.caixaLivreNoInicio(m.atDay(1), m.atEndOfMonth(), OrigemLancamento.ABERTURA, Natureza.D);
        BigDecimal saldoInicial = saldo;
        List<MesRadar> meses = new ArrayList<>();
        BigDecimal receitasTotal = BigDecimal.ZERO;
        BigDecimal colchao = BigDecimal.ZERO;
        for (int i = 0; i < 3; i++) {
            YearMonth mes = m.plusMonths(i);
            OrcamentoResponse grade = grades.computeIfAbsent(mes.getYear(), ano -> orcamentoService.grade(ano, null));
            if (i > 0 && grade.itens().stream().noneMatch(it -> it.id() != null) && avisos.stream().noneMatch(a -> a.contains(mes.getYear() + ":"))) {
                avisos.add("Sem orçamento para " + mes.getYear() + ": os meses desse ano usam só as parcelas dos contratos");
            }
            Previsto previsto = previsto(grade, mes, contas);
            MesRadar linha = i == 0 ? mesCorrente(mes, previsto, saldo) : mesPrevisto(mes, previsto, saldo);
            meses.add(linha);
            saldo = linha.saldoFinal();
            receitasTotal = receitasTotal.add(linha.receitas());
            colchao = colchao.max(previsto.parcelas().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add));
        }

        String semaforo = saldo.signum() < 0 ? "VERMELHO" : saldo.compareTo(colchao) < 0 ? "AMARELO" : "VERDE";
        BigDecimal deficit = saldo.signum() < 0 ? saldo.negate() : BigDecimal.ZERO;
        BigDecimal corte = deficit.divide(BigDecimal.valueOf(3), 2, RoundingMode.HALF_UP);
        BigDecimal receitaMedia = receitasTotal.divide(BigDecimal.valueOf(3), 2, RoundingMode.HALF_UP);
        BigDecimal atrasados = contratoRepository.findAll().stream()
                .filter(c -> c.getStatus() == StatusContrato.ATRASADO_ACORDO)
                .map(contratoService::saldoAtual)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new RadarResponse(data, saldoInicial, meses, saldo, colchao, semaforo, deficit, corte, receitaMedia,
                receitaMedia.add(corte), atrasados, avisos);
    }

    /** M: max(previsto, realizado) por conta e por contrato; conta ou contrato só realizado também entra. */
    private MesRadar mesCorrente(YearMonth mes, Previsto previsto, BigDecimal saldoInicial) {
        Map<String, BigDecimal> realizado = new HashMap<>();
        for (Object[] l : partidaRepository.realizadoPorConta(mes.atDay(1), mes.atEndOfMonth(), FORA_DO_REALIZADO,
                OrigemLancamento.PAGAMENTO_PARCELA, Regime.BENEFICIO_VA)) {
            String codigo = (String) l[0];
            boolean receita = codigo.startsWith("4.");
            // Receita cresce no crédito; despesa e aporte, no débito
            BigDecimal efeito = (l[1] == Natureza.D) != receita ? (BigDecimal) l[2] : ((BigDecimal) l[2]).negate();
            realizado.merge(codigo, efeito, BigDecimal::add);
        }
        Map<Long, BigDecimal> pagas = new HashMap<>();
        for (Object[] l : partidaRepository.parcelasPagasPorContrato(mes.atDay(1), mes.atEndOfMonth(),
                OrigemLancamento.PAGAMENTO_PARCELA, Natureza.D)) {
            pagas.put((Long) l[0], (BigDecimal) l[1]);
        }
        BigDecimal receitas = BigDecimal.ZERO;
        BigDecimal despesas = BigDecimal.ZERO;
        for (String codigo : uniao(previsto.porConta().keySet(), realizado.keySet())) {
            BigDecimal valor = previsto.porConta().getOrDefault(codigo, BigDecimal.ZERO).max(realizado.getOrDefault(codigo, BigDecimal.ZERO));
            if (codigo.startsWith("4.")) {
                receitas = receitas.add(valor);
            } else {
                despesas = despesas.add(valor);
            }
        }
        BigDecimal parcelas = BigDecimal.ZERO;
        for (Long contrato : uniao(previsto.parcelas().keySet(), pagas.keySet())) {
            parcelas = parcelas.add(previsto.parcelas().getOrDefault(contrato, BigDecimal.ZERO).max(pagas.getOrDefault(contrato, BigDecimal.ZERO)));
        }
        return linha(mes, MAIOR, receitas, despesas, parcelas, saldoInicial);
    }

    private static MesRadar mesPrevisto(YearMonth mes, Previsto previsto, BigDecimal saldoInicial) {
        BigDecimal receitas = BigDecimal.ZERO;
        BigDecimal despesas = BigDecimal.ZERO;
        for (Map.Entry<String, BigDecimal> e : previsto.porConta().entrySet()) {
            if (e.getKey().startsWith("4.")) {
                receitas = receitas.add(e.getValue());
            } else {
                despesas = despesas.add(e.getValue());
            }
        }
        BigDecimal parcelas = previsto.parcelas().values().stream().reduce(BigDecimal.ZERO, BigDecimal::add);
        return linha(mes, PREVISTO, receitas, despesas, parcelas, saldoInicial);
    }

    private static MesRadar linha(YearMonth mes, String base, BigDecimal receitas, BigDecimal despesas, BigDecimal parcelas,
                                  BigDecimal saldoInicial) {
        BigDecimal fluxo = receitas.subtract(despesas).subtract(parcelas);
        return new MesRadar(mes.toString(), base, receitas, despesas, parcelas, fluxo, saldoInicial.add(fluxo));
    }

    /** Previsto do mês: rubricas por conta (sem as do VA) e parcelas por contrato. */
    private static Previsto previsto(OrcamentoResponse grade, YearMonth mes, Map<String, Conta> contas) {
        Map<String, BigDecimal> porConta = new HashMap<>();
        Map<Long, BigDecimal> parcelas = new HashMap<>();
        int indice = mes.getMonthValue() - 1;
        for (ItemOrcamentoResponse item : grade.itens()) {
            BigDecimal valor = item.valores().get(indice);
            if (item.grupo() == GrupoOrcamentario.PARCELA_DIVIDA) {
                parcelas.merge(item.contratoId(), valor, BigDecimal::add);
                continue;
            }
            Conta conta = contas.get(item.codigoConta());
            if (conta != null && conta.getRegime() == Regime.BENEFICIO_VA) {
                continue;
            }
            porConta.merge(item.codigoConta(), valor, BigDecimal::add);
        }
        return new Previsto(porConta, parcelas);
    }

    private static <T> Set<T> uniao(Set<T> a, Set<T> b) {
        Set<T> todos = new java.util.HashSet<>(a);
        todos.addAll(b);
        return todos;
    }

    private record Previsto(Map<String, BigDecimal> porConta, Map<Long, BigDecimal> parcelas) {
    }
}
