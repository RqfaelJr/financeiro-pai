package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.Regime;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.domain.orcamento.ItemOrcamento;
import junior.rafael.financeiro.repository.ItemOrcamentoRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.response.ItemOrcamentoResponse;
import junior.rafael.financeiro.response.PrevistoRealizadoLinha;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import static junior.rafael.financeiro.service.BalancoOrcamentarioService.titularidades;

/**
 * Previsto × realizado por conta e mês (Manual 5.4, item 6.b.iii), com as regras do BO: parcela cheia (juros +
 * amortização) na conta do contrato, abertura, ajustes de contrato e VA fora, e aporte de previdência sem a
 * contrapartida patronal.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PrevistoRealizadoService {

    private static final int MESES = 12;

    private final ItemOrcamentoRepository itemRepository;
    private final OrcamentoService orcamentoService;
    private final PartidaRepository partidaRepository;

    /** Titular nulo = consolidado. 12 linhas por conta com algum valor, por código da conta e mês. */
    public List<PrevistoRealizadoLinha> porContaEMes(int exercicio, Titularidade titular) {
        Map<String, ContaNoAno> contas = new TreeMap<>();
        for (ItemOrcamento item : itemRepository.findByExercicioOrderByContaCodigoAscIdAsc(exercicio)) {
            if (item.getConta().getRegime() == Regime.BENEFICIO_VA || (titular != null && item.getTitularidade() != titular)) {
                continue;
            }
            ContaNoAno c = conta(contas, item.getConta().getCodigo(), item.getConta().getTitulo());
            for (int m = 0; m < MESES; m++) {
                c.previsto[m] = c.previsto[m].add(item.getValores().get(m));
            }
        }
        for (ItemOrcamentoResponse parcela : orcamentoService.parcelasDerivadas(exercicio, titular)) {
            ContaNoAno c = conta(contas, parcela.codigoConta(), parcela.tituloConta());
            for (int m = 0; m < MESES; m++) {
                c.previsto[m] = c.previsto[m].add(parcela.valores().get(m));
            }
        }
        realizado(exercicio, titular, contas);

        List<PrevistoRealizadoLinha> linhas = new ArrayList<>();
        contas.forEach((codigo, c) -> {
            if (Arrays.stream(c.previsto).allMatch(v -> v.signum() == 0) && Arrays.stream(c.realizado).allMatch(v -> v.signum() == 0)) {
                return;
            }
            for (int m = 0; m < MESES; m++) {
                linhas.add(new PrevistoRealizadoLinha(codigo, c.titulo, m + 1, c.previsto[m], c.realizado[m],
                        c.realizado[m].subtract(c.previsto[m])));
            }
        });
        return linhas;
    }

    private void realizado(int exercicio, Titularidade titular, Map<String, ContaNoAno> contas) {
        List<Partida> partidas = partidaRepository.doPeriodo(LocalDate.of(exercicio, 1, 1), LocalDate.of(exercicio, 12, 31),
                titularidades(titular));
        for (LancamentoDoPeriodo l : LancamentoDoPeriodo.agrupar(partidas)) {
            if (l.foraDoOrcamento()) {
                continue;
            }
            int m = l.lancamento().getData().getMonthValue() - 1;
            if (l.origemEfetiva() == OrigemLancamento.PAGAMENTO_PARCELA && l.contrato() != null) {
                Conta conta = l.contrato().getConta();
                somar(contas, conta, m, l.totalDebitos().multiply(l.sinal()));
                continue;
            }
            boolean comCaixa = l.temConta("1.1.1.");
            boolean comPl = l.temConta("2.3.");
            for (Partida partida : l.partidas()) {
                Conta conta = partida.getConta();
                if (conta.getRegime() == Regime.BENEFICIO_VA) {
                    continue;
                }
                boolean debito = l.naturezaOriginal(partida) == Natureza.D;
                BigDecimal valor = partida.getValor().multiply(l.sinal());
                String codigo = conta.getCodigo();
                if (codigo.startsWith("4.")) {
                    somar(contas, conta, m, debito ? valor.negate() : valor);
                } else if (codigo.startsWith("3.") || (codigo.startsWith("1.2.") && !comPl)) {
                    somar(contas, conta, m, debito ? valor : valor.negate());
                } else if (conta.isPassivoExigivel() && (debito || comCaixa)) {
                    // Crédito em passivo só conta quando entra no caixa (nova captação), como no BO
                    somar(contas, conta, m, debito ? valor : valor.negate());
                }
            }
        }
    }

    private static void somar(Map<String, ContaNoAno> contas, Conta conta, int mes, BigDecimal valor) {
        ContaNoAno c = conta(contas, conta.getCodigo(), conta.getTitulo());
        c.realizado[mes] = c.realizado[mes].add(valor);
    }

    private static ContaNoAno conta(Map<String, ContaNoAno> contas, String codigo, String titulo) {
        return contas.computeIfAbsent(codigo, k -> new ContaNoAno(titulo));
    }

    private static final class ContaNoAno {
        final String titulo;
        final BigDecimal[] previsto = zeros();
        final BigDecimal[] realizado = zeros();

        ContaNoAno(String titulo) {
            this.titulo = titulo;
        }

        private static BigDecimal[] zeros() {
            BigDecimal[] z = new BigDecimal[MESES];
            Arrays.fill(z, BigDecimal.ZERO);
            return z;
        }
    }
}
