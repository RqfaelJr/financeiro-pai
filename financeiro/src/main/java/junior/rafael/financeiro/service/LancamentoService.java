package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import junior.rafael.financeiro.domain.lancamento.Lancamento;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.domain.lancamento.OrigemLancamento;
import junior.rafael.financeiro.domain.lancamento.Partida;
import junior.rafael.financeiro.exception.RecursoNaoEncontradoException;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.ContratoPassivoRepository;
import junior.rafael.financeiro.repository.LancamentoRepository;
import junior.rafael.financeiro.request.LancamentoRequest;
import junior.rafael.financeiro.request.PartidaRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.List;
import java.util.Objects;

@Service
@RequiredArgsConstructor
public class LancamentoService {

    private final LancamentoRepository lancamentoRepository;
    private final ContaRepository contaRepository;
    private final ContratoPassivoRepository contratoRepository;

    @Transactional(readOnly = true)
    public List<Lancamento> listar() {
        return lancamentoRepository.findAllByOrderByDataDescIdDesc();
    }

    @Transactional
    public Lancamento criar(LancamentoRequest request) {
        return criar(request, OrigemLancamento.MANUAL);
    }

    @Transactional
    public Lancamento criar(LancamentoRequest request, OrigemLancamento origem) {
        if (request.idExterno() != null && lancamentoRepository.existsByIdExterno(request.idExterno())) {
            throw new RegraContabilException("ID_EXTERNO_DUPLICADO",
                    "Já existe um lançamento com idExterno " + request.idExterno());
        }
        Lancamento lancamento = new Lancamento();
        lancamento.setIdExterno(request.idExterno());
        lancamento.setOrigem(origem);
        preencher(lancamento, request);
        return lancamentoRepository.save(lancamento);
    }

    @Transactional
    public Lancamento editar(Long id, LancamentoRequest request) {
        Lancamento lancamento = buscar(id);
        preencher(lancamento, request);
        return lancamento;
    }

    @Transactional
    public void excluir(Long id) {
        lancamentoRepository.delete(buscar(id));
    }

    private Lancamento buscar(Long id) {
        return lancamentoRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Lançamento " + id + " não encontrado"));
    }

    private void preencher(Lancamento lancamento, LancamentoRequest request) {
        if (request.data() == null || request.titularidade() == null) {
            throw new RegraContabilException("CAMPO_OBRIGATORIO", "Data e titularidade são obrigatórias");
        }
        List<Partida> partidas = montarPartidas(request.partidas());
        lancamento.setData(request.data());
        lancamento.setHistorico(request.historico());
        lancamento.setTitularidade(request.titularidade());
        lancamento.setCategoria(request.categoria());
        lancamento.substituirPartidas(partidas);
    }

    private List<Partida> montarPartidas(List<PartidaRequest> requests) {
        List<PartidaRequest> linhas = Objects.requireNonNullElse(requests, List.of());

        if (linhas.stream().anyMatch(p -> p.valor() == null || p.valor().signum() <= 0)) {
            throw new RegraContabilException("VALOR_INVALIDO", "Todo valor de partida deve ser maior que zero");
        }
        boolean temDebito = linhas.stream().anyMatch(p -> p.natureza() == Natureza.D);
        boolean temCredito = linhas.stream().anyMatch(p -> p.natureza() == Natureza.C);
        if (!temDebito || !temCredito) {
            throw new RegraContabilException("PARTIDAS_INCOMPLETAS",
                    "O lançamento precisa de pelo menos um débito e um crédito");
        }

        List<Partida> partidas = linhas.stream()
                .map(p -> {
                    Conta conta = contaLancavel(p.contaId());
                    return new Partida(conta, p.natureza(), p.valor(), contrato(p.contratoId(), conta));
                })
                .toList();

        BigDecimal debitos = soma(partidas, Natureza.D);
        BigDecimal creditos = soma(partidas, Natureza.C);
        if (debitos.compareTo(creditos) != 0) {
            throw new RegraContabilException("PARTIDAS_DESBALANCEADAS",
                    "Soma dos débitos (" + debitos + ") difere da soma dos créditos (" + creditos + ")");
        }
        return partidas;
    }

    private Conta contaLancavel(Long contaId) {
        Conta conta = contaRepository.findById(contaId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta " + contaId + " não encontrada"));
        if (!conta.isLancavel()) {
            throw new RegraContabilException("CONTA_NAO_LANCAVEL",
                    "A conta " + conta.getCodigo() + " não recebe lançamentos (sintética ou inativa)");
        }
        return conta;
    }

    private ContratoPassivo contrato(Long contratoId, Conta conta) {
        if (contratoId == null) {
            return null;
        }
        if (conta.classe() != 2) {
            throw new RegraContabilException("CONTRATO_EM_CONTA_INVALIDA",
                    "Só partidas em contas de passivo podem ser vinculadas a contrato (conta " + conta.getCodigo() + ")");
        }
        return contratoRepository.findById(contratoId)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Contrato " + contratoId + " não encontrado"));
    }

    private static BigDecimal soma(List<Partida> partidas, Natureza natureza) {
        return partidas.stream()
                .filter(p -> p.getNatureza() == natureza)
                .map(Partida::getValor)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }
}
