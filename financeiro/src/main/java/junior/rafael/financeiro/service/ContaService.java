package junior.rafael.financeiro.service;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.NaturezaConta;
import junior.rafael.financeiro.domain.conta.StatusConta;
import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.domain.conta.TitulosSinteticas;
import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.lancamento.Natureza;
import junior.rafael.financeiro.exception.RecursoNaoEncontradoException;
import junior.rafael.financeiro.exception.RegraContabilException;
import junior.rafael.financeiro.repository.ContaRepository;
import junior.rafael.financeiro.repository.PartidaRepository;
import junior.rafael.financeiro.request.ContaRequest;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

@Service
@RequiredArgsConstructor
public class ContaService {

    /** Máscara C.G.S.CC das contas analíticas, classes 1 a 4. */
    private static final Pattern CODIGO_ANALITICA = Pattern.compile("[1-4]\\.\\d\\.\\d\\.\\d{2}");

    private final ContaRepository contaRepository;
    private final PartidaRepository partidaRepository;

    @Transactional(readOnly = true)
    public List<Conta> listar() {
        return contaRepository.findAllByOrderByCodigo();
    }

    @Transactional(readOnly = true)
    public List<Conta> listarLancaveis() {
        return contaRepository.findAllByTipoAndStatusOrderByCodigo(TipoConta.ANALITICA, StatusConta.ATIVA);
    }

    /** Cria uma conta analítica e, se faltarem, as sintéticas acima dela. */
    @Transactional
    public Conta criar(ContaRequest request) {
        String codigo = request.codigo() == null ? "" : request.codigo().trim();
        if (!CODIGO_ANALITICA.matcher(codigo).matches()) {
            throw new RegraContabilException("CODIGO_INVALIDO",
                    "Código " + codigo + " fora da máscara C.G.S.CC (ex.: 1.1.1.01)");
        }
        if (contaRepository.findByCodigo(codigo).isPresent()) {
            throw new RegraContabilException("CODIGO_DUPLICADO", "Já existe a conta " + codigo);
        }
        Conta conta = nova(codigo, request.titulo(), TipoConta.ANALITICA, sinteticaPai(codigo));
        conta.setClassificacaoDfc(request.classificacaoDfc() == null ? ClassificacaoDfc.NAO_SE_APLICA : request.classificacaoDfc());
        conta.setRegime(request.regime());
        conta.setTitularidadeSugerida(request.titularidadeSugerida());
        conta.setGastoVariavel(gastoVariavel(codigo, request.gastoVariavel()));
        return contaRepository.save(conta);
    }

    /** Busca a conta pelo código; se não existir, cria como analítica (usado para contas padrão do sistema). */
    @Transactional
    public Conta obterOuCriar(String codigo, String titulo, ClassificacaoDfc classificacaoDfc) {
        return contaRepository.findByCodigo(codigo)
                .orElseGet(() -> criar(new ContaRequest(codigo, titulo, classificacaoDfc, null, null)));
    }

    @Transactional
    public Conta editar(Long id, ContaRequest request) {
        Conta conta = buscar(id);
        conta.setTitulo(request.titulo());
        if (request.classificacaoDfc() != null) {
            conta.setClassificacaoDfc(request.classificacaoDfc());
        }
        conta.setRegime(request.regime());
        conta.setTitularidadeSugerida(request.titularidadeSugerida());
        if (request.gastoVariavel() != null) {
            conta.setGastoVariavel(gastoVariavel(conta.getCodigo(), request.gastoVariavel()));
        }
        return conta;
    }

    /** Só despesa (classe 3) pode ser gasto variável da Norma 3. */
    private static boolean gastoVariavel(String codigo, Boolean pedido) {
        boolean variavel = Boolean.TRUE.equals(pedido);
        if (variavel && !codigo.startsWith("3.")) {
            throw new RegraContabilException("GASTO_VARIAVEL_INVALIDO",
                    "Só despesas (classe 3) consomem o teto de gastos variáveis, não " + codigo);
        }
        return variavel;
    }

    @Transactional(readOnly = true)
    public Set<Long> idsMovimentadas() {
        return partidaRepository.idsDeContasMovimentadas();
    }

    @Transactional(readOnly = true)
    public boolean movimentada(Conta conta) {
        return partidaRepository.existsByConta(conta);
    }

    /**
     * Conta patrimonial (classes 1 e 2) só inativa com saldo zerado: senão o saldo some das telas de lançamento e
     * continua no BP. Contas de resultado (3 e 4) acumulam o histórico do exercício e inativam com qualquer saldo.
     */
    @Transactional
    public void inativar(Long id) {
        Conta conta = buscar(id);
        String codigo = conta.getCodigo();
        if (codigo.startsWith("1.") || codigo.startsWith("2.")) {
            BigDecimal saldo = saldo(codigo, LocalDate.of(9999, 12, 31));
            if (saldo.signum() != 0) {
                throw new RegraContabilException("CONTA_COM_SALDO", "A conta " + codigo + " tem saldo de R$ " + saldo
                        + "; zere o saldo (transferência ou baixa) antes de inativar");
            }
        }
        conta.setStatus(StatusConta.INATIVA);
    }

    @Transactional
    public void reativar(Long id) {
        buscar(id).setStatus(StatusConta.ATIVA);
    }

    @Transactional
    public void excluir(Long id) {
        Conta conta = buscar(id);
        if (partidaRepository.existsByConta(conta)) {
            throw new RegraContabilException("CONTA_COM_LANCAMENTOS",
                    "A conta " + conta.getCodigo() + " tem lançamentos; inative-a em vez de excluir");
        }
        if (contaRepository.existsByPai(conta)) {
            throw new RegraContabilException("CONTA_COM_FILHAS",
                    "A conta " + conta.getCodigo() + " tem contas abaixo dela");
        }
        contaRepository.delete(conta);
    }

    /** Saldo acumulado até a data, no sentido da natureza da conta (sintéticas somam as filhas). */
    @Transactional(readOnly = true)
    public BigDecimal saldo(String codigo, LocalDate ate) {
        BigDecimal debitosMenosCreditos = partidaRepository.debitosMenosCreditos(codigo, codigo + ".%", Natureza.D, ate);
        return NaturezaConta.daClasse(codigo) == NaturezaConta.DEVEDORA
                ? debitosMenosCreditos
                : debitosMenosCreditos.negate();
    }

    public Conta buscar(Long id) {
        return contaRepository.findById(id)
                .orElseThrow(() -> new RecursoNaoEncontradoException("Conta " + id + " não encontrada"));
    }

    private Conta sinteticaPai(String codigo) {
        int ultimoPonto = codigo.lastIndexOf('.');
        if (ultimoPonto < 0) {
            return null;
        }
        String codigoPai = codigo.substring(0, ultimoPonto);
        return contaRepository.findByCodigo(codigoPai)
                .orElseGet(() -> contaRepository.save(
                        nova(codigoPai, TitulosSinteticas.de(codigoPai), TipoConta.SINTETICA, sinteticaPai(codigoPai))));
    }

    private static Conta nova(String codigo, String titulo, TipoConta tipo, Conta pai) {
        Conta conta = new Conta();
        conta.setCodigo(codigo);
        conta.setTitulo(titulo);
        conta.setTipo(tipo);
        conta.setPai(pai);
        conta.setNatureza(NaturezaConta.daClasse(codigo));
        conta.setClassificacaoDfc(ClassificacaoDfc.NAO_SE_APLICA);
        conta.setStatus(StatusConta.ATIVA);
        return conta;
    }
}
