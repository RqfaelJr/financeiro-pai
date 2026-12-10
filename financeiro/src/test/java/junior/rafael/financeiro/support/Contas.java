package junior.rafael.financeiro.support;

import junior.rafael.financeiro.domain.conta.ClassificacaoDfc;
import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.NaturezaConta;
import junior.rafael.financeiro.domain.conta.StatusConta;
import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.repository.ContaRepository;

/** Atalhos para criar contas em testes, sem passar pelas regras do ContaService. */
public final class Contas {

    private Contas() {
    }

    public static Conta analitica(ContaRepository repo, String codigo, String titulo) {
        return salvar(repo, codigo, titulo, TipoConta.ANALITICA, StatusConta.ATIVA);
    }

    public static Conta sintetica(ContaRepository repo, String codigo, String titulo) {
        return salvar(repo, codigo, titulo, TipoConta.SINTETICA, StatusConta.ATIVA);
    }

    public static Conta inativa(ContaRepository repo, String codigo, String titulo) {
        return salvar(repo, codigo, titulo, TipoConta.ANALITICA, StatusConta.INATIVA);
    }

    private static Conta salvar(ContaRepository repo, String codigo, String titulo, TipoConta tipo, StatusConta status) {
        Conta conta = new Conta();
        conta.setCodigo(codigo);
        conta.setTitulo(titulo);
        conta.setNatureza(NaturezaConta.daClasse(codigo));
        conta.setTipo(tipo);
        conta.setClassificacaoDfc(ClassificacaoDfc.NAO_SE_APLICA);
        conta.setStatus(status);
        return repo.save(conta);
    }
}
