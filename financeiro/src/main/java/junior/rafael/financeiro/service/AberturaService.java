package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.NaturezaConta;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.domain.lancamento.Titularidade;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.LancamentoRepository;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Lançamentos de abertura em 01/01/2027, um por titular. Cada conta com saldo inicial vira uma partida,
 * e a diferença vai para 2.3.1.01 (Patrimônio Líquido / Balanço de Abertura).
 * O passivo exigível (2.1 e 2.2) não é digitado: sai da soma dos saldos iniciais dos contratos, para que
 * o saldo de cada contrato nunca se descole do Balanço Patrimonial.
 */
@Service
@RequiredArgsConstructor
public class AberturaService {

    public static final LocalDate DATA_ABERTURA = ContratoService.DATA_CARGA;
    public static final String CONTA_PL = "2.3.1.01";

    private final LancamentoRepository lancamentoRepository;
    private final LancamentoService lancamentoService;
    private final ContaService contaService;
    private final ContratoPassivoRepository contratoRepository;

    @Transactional(readOnly = true)
    public Optional<Lancamento> abertura(Titularidade titularidade) {
        return lancamentoRepository.findByIdExterno(idExterno(titularidade));
    }

    /** Saldos iniciais (no sentido da natureza de cada conta) do titular, sem a conta de PL. */
    @Transactional(readOnly = true)
    public Map<Conta, BigDecimal> saldosIniciais(Titularidade titularidade) {
        Map<Conta, BigDecimal> saldos = new LinkedHashMap<>();
        abertura(titularidade).ifPresent(l -> l.getPartidas().stream()
                .filter(p -> !p.getConta().getCodigo().equals(CONTA_PL))
                .forEach(p -> saldos.merge(p.getConta(), saldoNatural(p), BigDecimal::add)));
        return saldos;
    }

    /** Altera o saldo inicial de uma conta, movendo-a para o titular informado. */
    @Transactional
    public void definirSaldoInicial(Long contaId, Titularidade titularidade, BigDecimal valor) {
        Conta conta = contaService.buscar(contaId);
        if (conta.isDividaContratual()) {
            throw new RegraContabilException("SALDO_DE_PASSIVO_VEM_DOS_CONTRATOS",
                    "O saldo inicial de " + conta.getCodigo() + " é a soma dos contratos da conta; ajuste o inventário de passivos");
        }
        for (Titularidade outro : Titularidade.values()) {
            Map<Conta, BigDecimal> saldos = saldosIniciais(outro);
            boolean mudou = saldos.remove(conta) != null;
            if (outro == titularidade) {
                saldos.put(conta, valor);
                mudou = true;
            }
            if (mudou) {
                regravar(outro, saldos);
            }
        }
    }

    /** Refaz a abertura do titular depois de mudar os contratos dele. */
    @Transactional
    public void sincronizarContratos(Titularidade titularidade) {
        regravar(titularidade, saldosIniciais(titularidade));
    }

    /**
     * Cria, substitui ou remove o lançamento de abertura do titular a partir dos saldos informados.
     * Saldos de dívida informados são ignorados: vêm dos contratos do titular (valores de terceiros entram como vieram).
     */
    @Transactional
    public BigDecimal regravar(Titularidade titularidade, Map<Conta, BigDecimal> saldosInformados) {
        Map<Conta, BigDecimal> saldos = new LinkedHashMap<>();
        saldosInformados.forEach((conta, valor) -> {
            if (!conta.isDividaContratual()) {
                saldos.put(conta, valor);
            }
        });
        for (Object[] linha : contratoRepository.saldosIniciaisPorConta(titularidade)) {
            saldos.merge((Conta) linha[0], (BigDecimal) linha[1], BigDecimal::add);
        }

        List<PartidaRequest> partidas = new ArrayList<>();
        BigDecimal debitosMenosCreditos = BigDecimal.ZERO;
        for (Map.Entry<Conta, BigDecimal> e : saldos.entrySet()) {
            BigDecimal emDebito = e.getKey().getNatureza() == NaturezaConta.DEVEDORA ? e.getValue() : e.getValue().negate();
            if (emDebito.signum() != 0) {
                partidas.add(partida(e.getKey(), emDebito));
                debitosMenosCreditos = debitosMenosCreditos.add(emDebito);
            }
        }
        Optional<Lancamento> existente = abertura(titularidade);
        if (partidas.isEmpty()) {
            existente.ifPresent(l -> lancamentoService.excluir(l.getId()));
            return BigDecimal.ZERO;
        }
        BigDecimal patrimonioLiquido = debitosMenosCreditos;
        if (patrimonioLiquido.signum() != 0) {
            Conta pl = contaService.obterOuCriar(CONTA_PL, "Patrimônio Líquido / Balanço de Abertura", ClassificacaoDfc.NAO_SE_APLICA);
            partidas.add(partida(pl, patrimonioLiquido.negate()));
        }
        LancamentoRequest request = new LancamentoRequest(DATA_ABERTURA, "Balanço de Abertura 01/01/2027 — " + titularidade,
                titularidade, "Abertura", idExterno(titularidade), partidas);
        if (existente.isPresent()) {
            lancamentoService.editar(existente.get().getId(), request);
        } else {
            lancamentoService.criar(request, OrigemLancamento.ABERTURA);
        }
        return patrimonioLiquido;
    }

    private static PartidaRequest partida(Conta conta, BigDecimal emDebito) {
        return new PartidaRequest(conta.getId(), emDebito.signum() > 0 ? Natureza.D : Natureza.C, emDebito.abs());
    }

    private static BigDecimal saldoNatural(Partida p) {
        boolean aumenta = (p.getConta().getNatureza() == NaturezaConta.DEVEDORA) == (p.getNatureza() == Natureza.D);
        return aumenta ? p.getValor() : p.getValor().negate();
    }

    private static String idExterno(Titularidade titularidade) {
        return "ABERTURA-" + DATA_ABERTURA.getYear() + "-" + titularidade;
    }
}
