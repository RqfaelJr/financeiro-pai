package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.contrato.StatusContrato;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.AlteracaoOrcamentaria;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.domain.orcamento.ItemOrcamento;
import junior.rafael.financeiro.exception.RecursoNaoEncontradoException;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.AlteracaoOrcamentariaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.ItemOrcamentoRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.request.ItemOrcamentoRequest;
import junior.rafael.financeiro.response.AlteracaoOrcamentariaResponse;
import junior.rafael.financeiro.response.ItemOrcamentoResponse;
import junior.rafael.financeiro.response.OrcamentoResponse;
import junior.rafael.financeiro.response.TetoVariavelResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Orçamento anual (Manual 5.4, item 4): rubricas digitadas ou importadas, mais as parcelas de dívida derivadas
 * dos contratos. Toda mudança de dotação depois da inicial vira AlteracaoOrcamentaria.
 */
@Service
@RequiredArgsConstructor
public class OrcamentoService {

    public static final int MESES = 12;
    private static final LocalDate INICIO_DOS_TEMPOS = LocalDate.of(1900, 1, 1);

    private final ItemOrcamentoRepository itemRepository;
    private final AlteracaoOrcamentariaRepository alteracaoRepository;
    private final ContratoPassivoRepository contratoRepository;
    private final PartidaRepository partidaRepository;
    private final ContaService contaService;

    /** Grade do exercício; titular nulo = consolidado. */
    @Transactional(readOnly = true)
    public OrcamentoResponse grade(int exercicio, Titularidade titular) {
        List<ItemOrcamentoResponse> itens = new ArrayList<>();
        itemRepository.findByExercicioOrderByContaCodigoAscIdAsc(exercicio).stream()
                .filter(i -> titular == null || i.getTitularidade() == titular)
                .map(ItemOrcamentoResponse::of)
                .forEach(itens::add);
        itens.addAll(parcelasDerivadas(exercicio, titular));

        Map<GrupoOrcamentario, List<BigDecimal>> totais = new EnumMap<>(GrupoOrcamentario.class);
        for (GrupoOrcamentario g : GrupoOrcamentario.values()) {
            totais.put(g, zeros());
        }
        List<BigDecimal> resultado = zeros();
        for (ItemOrcamentoResponse i : itens) {
            List<BigDecimal> total = totais.get(i.grupo());
            for (int m = 0; m < MESES; m++) {
                BigDecimal v = i.valores().get(m);
                total.set(m, total.get(m).add(v));
                resultado.set(m, i.grupo().receita() ? resultado.get(m).add(v) : resultado.get(m).subtract(v));
            }
        }
        return new OrcamentoResponse(exercicio, itens, totais, resultado);
    }

    /**
     * Uma linha PARCELA_DIVIDA por contrato ATIVO ou CARENCIA_FUTURA. O cronograma é fixo: começa no início da
     * carência e dura as parcelas a vencer mais as já pagas, então pagar uma parcela não muda o orçamento.
     */
    @Transactional(readOnly = true)
    public List<ItemOrcamentoResponse> parcelasDerivadas(int exercicio, Titularidade titular) {
        return contratoRepository.findAll().stream()
                .filter(c -> c.getStatus() == StatusContrato.ATIVO || c.getStatus() == StatusContrato.CARENCIA_FUTURA)
                .filter(c -> titular == null || c.getTitularidade() == titular)
                .sorted(Comparator.comparing((ContratoPassivo c) -> c.getConta().getCodigo()).thenComparing(ContratoPassivo::getId))
                .map(c -> parcelas(c, exercicio))
                .filter(i -> i.total().signum() != 0)
                .toList();
    }

    private ItemOrcamentoResponse parcelas(ContratoPassivo c, int exercicio) {
        YearMonth primeira = primeiraParcela(c);
        long total = Objects.requireNonNullElse(c.getParcelasAVencer(), 0)
                + partidaRepository.lancamentosDepoisDe(c, OrigemLancamento.PAGAMENTO_PARCELA, INICIO_DOS_TEMPOS);
        BigDecimal parcela = Objects.requireNonNullElse(c.getValorParcela(), BigDecimal.ZERO);
        List<BigDecimal> valores = zeros();
        for (int m = 0; m < MESES; m++) {
            long indice = ChronoUnit.MONTHS.between(primeira, YearMonth.of(exercicio, m + 1));
            if (indice >= 0 && indice < total) {
                valores.set(m, parcela);
            }
        }
        String rubrica = c.getCredor() + (c.getNumeroContrato() == null ? "" : " (Contr. " + c.getNumeroContrato() + ")");
        Conta conta = c.getConta();
        return new ItemOrcamentoResponse(null, conta.getId(), conta.getCodigo(), conta.getTitulo(), rubrica,
                "Parcela derivada do contrato", c.getTitularidade(), GrupoOrcamentario.PARCELA_DIVIDA,
                List.copyOf(valores), soma(valores), c.getId());
    }

    /** Início da carência; sem ele, o mês seguinte à contratação posterior à carga, ou janeiro/2027. */
    private static YearMonth primeiraParcela(ContratoPassivo c) {
        if (c.getInicioCarencia() != null) {
            return YearMonth.from(c.getInicioCarencia());
        }
        if (c.getDataContratacao() != null && c.getDataContratacao().isAfter(ContratoService.DATA_CARGA)) {
            return YearMonth.from(c.getDataContratacao()).plusMonths(1);
        }
        return YearMonth.from(ContratoService.DATA_CARGA);
    }

    /**
     * Norma 3: teto do mês = soma das rubricas GASTO_VARIAVEL (todos os titulares); consumo = despesas lançadas nas
     * contas de gasto variável. A semana é um quarto do teto, em blocos de 7 dias a partir do dia 1; a última
     * semana vai do dia 22 ao fim do mês.
     */
    @Transactional(readOnly = true)
    public TetoVariavelResponse tetoVariavel(LocalDate data) {
        YearMonth mes = YearMonth.from(data);
        BigDecimal tetoMes = itemRepository.findByExercicioOrderByContaCodigoAscIdAsc(mes.getYear()).stream()
                .filter(i -> i.getGrupo() == GrupoOrcamentario.GASTO_VARIAVEL)
                .map(i -> i.getValores().get(mes.getMonthValue() - 1))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        int semana = Math.min((data.getDayOfMonth() - 1) / 7, 3);
        LocalDate inicioSemana = mes.atDay(semana * 7 + 1);
        LocalDate fimSemana = semana == 3 ? mes.atEndOfMonth() : inicioSemana.plusDays(6);
        return new TetoVariavelResponse(data,
                periodo(mes.atDay(1), mes.atEndOfMonth(), tetoMes),
                periodo(inicioSemana, fimSemana, tetoMes.divide(BigDecimal.valueOf(4), 2, RoundingMode.HALF_EVEN)));
    }

    private TetoVariavelResponse.Periodo periodo(LocalDate inicio, LocalDate fim, BigDecimal teto) {
        BigDecimal consumido = partidaRepository.gastosVariaveis(inicio, fim, Natureza.D);
        BigDecimal disponivel = teto.subtract(consumido).max(BigDecimal.ZERO);
        if (teto.signum() == 0) {
            return new TetoVariavelResponse.Periodo(inicio, fim, teto, consumido, disponivel, null, "SEM_TETO");
        }
        BigDecimal percentual = consumido.multiply(BigDecimal.valueOf(100)).divide(teto, 1, RoundingMode.HALF_EVEN);
        String nivel = percentual.compareTo(BigDecimal.valueOf(100)) >= 0 ? "VERMELHO"
                : percentual.compareTo(BigDecimal.valueOf(80)) >= 0 ? "AMARELO" : "VERDE";
        return new TetoVariavelResponse.Periodo(inicio, fim, teto, consumido, disponivel, percentual, nivel);
    }

    /** Item novo pela tela: cada mês com valor vira alteração a partir de zero (crédito adicional). */
    @Transactional
    public ItemOrcamentoResponse criar(ItemOrcamentoRequest request) {
        String motivo = motivo(request.motivo());
        Conta conta = contaService.buscar(request.contaId());
        ItemOrcamento item = novoItem(request.exercicio(), conta, request.rubrica(), request.descricao(),
                request.titularidade(), request.grupo(), zeros());
        registrarAlteracoes(item, valores(request.valores()), motivo);
        return ItemOrcamentoResponse.of(item);
    }

    @Transactional
    public ItemOrcamentoResponse editar(Long id, ItemOrcamentoRequest request) {
        ItemOrcamento item = buscar(id);
        if (request.contaId() != null && !request.contaId().equals(item.getConta().getId())) {
            throw new RegraContabilException("CONTA_DO_ITEM_IMUTAVEL",
                    "A conta de um item do orçamento não muda; zere este item e crie outro na conta certa");
        }
        String rubrica = rubrica(request.rubrica());
        if (!rubrica.equals(item.getRubrica())) {
            exigirRubricaLivre(item.getExercicio(), item.getConta(), rubrica);
            item.setRubrica(rubrica);
        }
        item.setDescricao(request.descricao());
        if (request.titularidade() != null) {
            item.setTitularidade(request.titularidade());
        }
        item.setGrupo(grupo(item.getConta(), request.grupo() == null ? item.getGrupo() : request.grupo()));
        List<BigDecimal> novos = valores(request.valores());
        if (!mesmosValores(item.getValores(), novos)) {
            registrarAlteracoes(item, novos, motivo(request.motivo()));
        }
        return ItemOrcamentoResponse.of(item);
    }

    @Transactional(readOnly = true)
    public List<AlteracaoOrcamentariaResponse> alteracoes(int exercicio) {
        return alteracaoRepository.findByItemExercicioOrderByRegistradoEmDescIdDesc(exercicio).stream()
                .map(AlteracaoOrcamentariaResponse::of).toList();
    }

    /** Cria e grava o item com a dotação informada, sem alteração (dotação inicial). */
    @Transactional
    public ItemOrcamento novoItem(int exercicio, Conta conta, String rubrica, String descricao, Titularidade titular,
                                  GrupoOrcamentario grupo, List<BigDecimal> valores) {
        if (!conta.isLancavel()) {
            throw new RegraContabilException("CONTA_NAO_LANCAVEL",
                    "Orçamento só em conta analítica ativa, não em " + conta.getCodigo());
        }
        String nome = rubrica(rubrica);
        exigirRubricaLivre(exercicio, conta, nome);
        ItemOrcamento item = new ItemOrcamento();
        item.setExercicio(exercicio);
        item.setConta(conta);
        item.setRubrica(nome);
        item.setDescricao(descricao);
        item.setTitularidade(titular != null ? titular
                : Objects.requireNonNullElse(conta.getTitularidadeSugerida(), Titularidade.COMUM));
        item.setGrupo(grupo(conta, grupo));
        item.setValores(new ArrayList<>(valores(valores)));
        return itemRepository.save(item);
    }

    /** Uma alteração por mês que mudou, com vigência no 1º dia do mês. Devolve quantos meses mudaram. */
    @Transactional
    public int registrarAlteracoes(ItemOrcamento item, List<BigDecimal> novos, String motivo) {
        int alterados = 0;
        for (int m = 0; m < MESES; m++) {
            BigDecimal anterior = item.getValores().get(m);
            BigDecimal novo = novos.get(m);
            if (anterior.compareTo(novo) != 0) {
                alteracaoRepository.save(new AlteracaoOrcamentaria(item, anterior, novo,
                        LocalDate.of(item.getExercicio(), m + 1, 1), motivo));
                item.getValores().set(m, novo);
                alterados++;
            }
        }
        return alterados;
    }

    /**
     * Grupo pela conta: 4.1/4.2/4.3 receitas, 1.2 aporte de previdência, classe 3 despesa fixa ou, se a conta é de
     * gasto variável, teto da Norma 3. Parcelas de dívida (classe 2) não são digitadas: vêm dos contratos.
     */
    public static GrupoOrcamentario grupo(Conta conta, GrupoOrcamentario pedido) {
        String codigo = conta.getCodigo();
        GrupoOrcamentario grupo;
        if (codigo.startsWith("4.1.")) {
            grupo = GrupoOrcamentario.RECEITA_ORDINARIA;
        } else if (codigo.startsWith("4.2.")) {
            grupo = GrupoOrcamentario.RENDA_EXTRA;
        } else if (codigo.startsWith("4.3.")) {
            grupo = GrupoOrcamentario.RECEITA_FINANCEIRA;
        } else if (codigo.startsWith("1.2.")) {
            grupo = GrupoOrcamentario.APORTE_PREVIDENCIA;
        } else if (conta.classe() == 3) {
            grupo = conta.isGastoVariavel() ? GrupoOrcamentario.GASTO_VARIAVEL : GrupoOrcamentario.DESPESA_FIXA_SAUDE;
            if (pedido != null && pedido != grupo) {
                throw new RegraContabilException("GRUPO_INVALIDO", conta.isGastoVariavel()
                        ? "A conta " + codigo + " é de gasto variável (Norma 3): o orçamento dela é teto variável"
                        : "Teto de gasto variável só em conta marcada como gasto variável; " + codigo + " é despesa fixa");
            }
        } else {
            throw new RegraContabilException("GRUPO_INVALIDO", "A conta " + codigo + " não recebe orçamento digitado"
                    + (conta.classe() == 2 ? ": parcelas de dívida saem dos contratos" : ""));
        }
        if (pedido != null && pedido != grupo) {
            throw new RegraContabilException("GRUPO_INVALIDO", "A conta " + codigo + " não pode ser orçada como " + pedido);
        }
        return grupo;
    }

    public ItemOrcamento buscar(Long id) {
        return itemRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Item de orçamento " + id + " não encontrado"));
    }

    public static boolean mesmosValores(List<BigDecimal> a, List<BigDecimal> b) {
        for (int m = 0; m < MESES; m++) {
            if (a.get(m).compareTo(b.get(m)) != 0) {
                return false;
            }
        }
        return true;
    }

    private void exigirRubricaLivre(int exercicio, Conta conta, String rubrica) {
        if (itemRepository.findByExercicioAndContaAndRubrica(exercicio, conta, rubrica).isPresent()) {
            throw new RegraContabilException("RUBRICA_DUPLICADA",
                    "Já existe a rubrica \"" + rubrica + "\" na conta " + conta.getCodigo() + " em " + exercicio);
        }
    }

    private static List<BigDecimal> valores(List<BigDecimal> valores) {
        if (valores == null || valores.size() != MESES) {
            throw new RegraContabilException("VALORES_INVALIDOS", "Informe os 12 meses do orçamento");
        }
        if (valores.stream().anyMatch(v -> v == null || v.signum() < 0)) {
            throw new RegraContabilException("VALORES_INVALIDOS", "Valores do orçamento não podem ser vazios nem negativos");
        }
        return valores;
    }

    private static String rubrica(String rubrica) {
        if (rubrica == null || rubrica.isBlank()) {
            throw new RegraContabilException("CAMPO_OBRIGATORIO", "Informe o nome da rubrica");
        }
        return rubrica.trim();
    }

    private static String motivo(String motivo) {
        if (motivo == null || motivo.isBlank()) {
            throw new RegraContabilException("MOTIVO_OBRIGATORIO", "Informe o motivo da alteração orçamentária");
        }
        return motivo.trim();
    }

    private static List<BigDecimal> zeros() {
        return new ArrayList<>(Collections.nCopies(MESES, BigDecimal.ZERO));
    }

    private static BigDecimal soma(List<BigDecimal> valores) {
        return valores.stream().reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
