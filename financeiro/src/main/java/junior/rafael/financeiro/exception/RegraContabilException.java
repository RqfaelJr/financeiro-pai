package junior.rafael.financeiro.exception;

import lombok.Getter;

@Getter
public class RegraContabilException extends RuntimeException {

    private final String codigo;

    public RegraContabilException(String codigo, String mensagem) {
        super(mensagem);
        this.codigo = codigo;
    }
}
