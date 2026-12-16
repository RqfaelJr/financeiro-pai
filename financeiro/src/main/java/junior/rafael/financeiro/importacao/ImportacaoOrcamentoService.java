package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.orcamento.GrupoOrcamentario;
import junior.rafael.financeiro.domain.orcamento.ItemOrcamento;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.importacao.LeitorPlanilhaOrcamento.Linha;
import junior.rafael.financeiro.importacao.LeitorPlanilhaOrcamento.Planilha;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ItemOrcamentoRepository;
import junior.rafael.financeiro.response.ItemOrcamentoResponse;
import junior.rafael.financeiro.service.OrcamentoService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;

/**
 * Importa a grade do orçamento da aba 6 da planilha (.xlsx). Seções 1, 2 e 4 viram itens; a seção 3 (parcelas)
 * só é conferida contra os contratos. Tudo é validado antes de gravar; a simulação não grava nada.
 */
@Service
@RequiredArgsConstructor
public class ImportacaoOrcamentoService {

    static final String MOTIVO_REIMPORTACAO = "Reimportação da planilha";
    private static final int SECAO_PARCELAS = 3;
    private static final Map<Integer, String> SECOES = Map.of(
            1, "Receitas", 2, "Despesas fixas", SECAO_PARCELAS, "Parcelas de dívidas", 4, "Gastos variáveis");
    private static final String[] MESES = {"jan", "fev", "mar", "abr", "mai", "jun", "jul", "ago", "set", "out", "nov", "dez"};

    private final OrcamentoService orcamentoService;
    private final ItemOrcamentoRepository itemRepository;
    private final ContaRepository contaRepository;

    @Transactional
    public ImportacaoOrcamentoResultado importar(int exercicio, byte[] xlsx, boolean simular) {
        Planilha planilha = LeitorPlanilhaOrcamento.ler(xlsx);
        List<Linha> linhas = planilha.linhas().stream().filter(l -> l.secao() != SECAO_PARCELAS).toList();
        if (linhas.isEmpty()) {
            throw new RegraContabilException("PLANILHA_INVALIDA", "Nenhuma rubrica encontrada na aba de orçamento");
        }
        conferirTotais(linhas, planilha.totais());
        Map<String, Conta> contas = contas(linhas);
        exigirRubricasUnicas(linhas);
        Map<Linha, GrupoOrcamentario> grupos = new HashMap<>();
        List<String> errosDeGrupo = new ArrayList<>();
        for (Linha l : linhas) {
            try {
                grupos.put(l, grupo(l, contas.get(l.codigoConta())));
            } catch (RegraContabilException e) {
                errosDeGrupo.add(e.getMessage());
            }
        }
        if (!errosDeGrupo.isEmpty()) {
            throw new RegraContabilException("GRUPO_INVALIDO", String.join("; ", errosDeGrupo));
        }

        int criados = 0;
        int alterados = 0;
        int iguais = 0;
        for (Linha l : linhas) {
            Conta conta = contas.get(l.codigoConta());
            Optional<ItemOrcamento> existente = itemRepository.findByExercicioAndContaAndRubrica(exercicio, conta, l.rubrica());
            if (existente.isEmpty()) {
                criados++;
                if (!simular) {
                    orcamentoService.novoItem(exercicio, conta, l.rubrica(), l.descricao(), l.titularidade(), grupos.get(l), l.valores());
                }
            } else if (OrcamentoService.mesmosValores(existente.get().getValores(), l.valores())) {
                iguais++;
            } else {
                alterados++;
                if (!simular) {
                    orcamentoService.registrarAlteracoes(existente.get(), l.valores(), MOTIVO_REIMPORTACAO);
                }
            }
        }
        return new ImportacaoOrcamentoResultado(simular, criados, alterados, iguais,
                avisosDeParcelas(exercicio, planilha.totais().get(SECAO_PARCELAS)));
    }

    /** A soma das rubricas de cada seção tem de bater com a linha TOTAL: protege contra mudança de layout. */
    private static void conferirTotais(List<Linha> linhas, Map<Integer, List<BigDecimal>> totais) {
        for (Map.Entry<Integer, List<BigDecimal>> total : totais.entrySet()) {
            if (total.getKey() == SECAO_PARCELAS) {
                continue;
            }
            for (int m = 0; m < OrcamentoService.MESES; m++) {
                int mes = m;
                BigDecimal soma = linhas.stream().filter(l -> l.secao() == total.getKey())
                        .map(l -> l.valores().get(mes)).reduce(BigDecimal.ZERO, BigDecimal::add);
                if (soma.compareTo(total.getValue().get(m)) != 0) {
                    throw new RegraContabilException("TOTAL_DIVERGENTE", SECOES.get(total.getKey()) + ", " + MESES[m]
                            + ": soma das rubricas " + moeda(soma) + " difere do TOTAL da planilha " + moeda(total.getValue().get(m)));
                }
            }
        }
    }

    private Map<String, Conta> contas(List<Linha> linhas) {
        Map<String, Conta> contas = new HashMap<>();
        Set<String> faltando = new TreeSet<>();
        for (Linha l : linhas) {
            contaRepository.findByCodigo(l.codigoConta()).ifPresentOrElse(
                    c -> contas.put(c.getCodigo(), c), () -> faltando.add(l.codigoConta()));
        }
        if (!faltando.isEmpty()) {
            throw new RegraContabilException("CONTA_INEXISTENTE",
                    "Contas da planilha que não existem no plano de contas: " + String.join(", ", faltando));
        }
        return contas;
    }

    private static void exigirRubricasUnicas(List<Linha> linhas) {
        Set<String> vistas = new HashSet<>();
        for (Linha l : linhas) {
            if (!vistas.add(l.codigoConta() + "|" + l.rubrica())) {
                throw new RegraContabilException("RUBRICA_DUPLICADA",
                        "Linha " + l.numero() + ": rubrica \"" + l.rubrica() + "\" repetida na conta " + l.codigoConta());
            }
        }
    }

    /**
     * Seção 4 é teto de gasto variável e exige conta de gasto variável; despesa da seção 2 exige conta fixa.
     * Nas demais o grupo sai da conta.
     */
    private static GrupoOrcamentario grupo(Linha l, Conta conta) {
        GrupoOrcamentario pedido = l.secao() == 4 ? GrupoOrcamentario.GASTO_VARIAVEL
                : l.secao() == 2 && conta.classe() == 3 ? GrupoOrcamentario.DESPESA_FIXA_SAUDE : null;
        try {
            return OrcamentoService.grupo(conta, pedido);
        } catch (RegraContabilException e) {
            throw new RegraContabilException(e.getCodigo(), "Linha " + l.numero() + ": " + e.getMessage());
        }
    }

    /** Parcelas da planilha × parcelas derivadas dos contratos, mês a mês. Não bloqueia: o contrato manda. */
    private List<String> avisosDeParcelas(int exercicio, List<BigDecimal> daPlanilha) {
        if (daPlanilha == null) {
            return List.of();
        }
        List<BigDecimal> dosContratos = new ArrayList<>(java.util.Collections.nCopies(OrcamentoService.MESES, BigDecimal.ZERO));
        for (ItemOrcamentoResponse p : orcamentoService.parcelasDerivadas(exercicio, null)) {
            for (int m = 0; m < OrcamentoService.MESES; m++) {
                dosContratos.set(m, dosContratos.get(m).add(p.valores().get(m)));
            }
        }
        List<String> avisos = new ArrayList<>();
        for (int m = 0; m < OrcamentoService.MESES; m++) {
            if (daPlanilha.get(m).compareTo(dosContratos.get(m)) != 0) {
                avisos.add("Parcelas de " + MESES[m] + "/" + exercicio + ": planilha " + moeda(daPlanilha.get(m))
                        + ", contratos " + moeda(dosContratos.get(m)) + " (o orçamento usa os contratos)");
            }
        }
        return avisos;
    }

    private static String moeda(BigDecimal valor) {
        return NumberFormat.getCurrencyInstance(Locale.forLanguageTag("pt-BR")).format(valor);
    }
}
