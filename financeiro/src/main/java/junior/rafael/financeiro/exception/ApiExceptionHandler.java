package junior.rafael.financeiro.exception;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;

@RestControllerAdvice
public class ApiExceptionHandler {

    @ExceptionHandler(RegraContabilException.class)
    public ResponseEntity<ErroResponse> regraContabil(RegraContabilException e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(new ErroResponse(e.getCodigo(), e.getMessage()));
    }

    /** Corpo malformado, enum ou data inválidos e parâmetros ausentes também são erro de validação (422). */
    @ExceptionHandler({HttpMessageNotReadableException.class, MethodArgumentTypeMismatchException.class,
            MissingServletRequestParameterException.class})
    public ResponseEntity<ErroResponse> entradaInvalida(Exception e) {
        return ResponseEntity.status(HttpStatus.UNPROCESSABLE_ENTITY)
                .body(new ErroResponse("ENTRADA_INVALIDA", mensagem(e)));
    }

    @ExceptionHandler(RecursoNaoEncontradoException.class)
    public ResponseEntity<ErroResponse> naoEncontrado(RecursoNaoEncontradoException e) {
        return ResponseEntity.status(HttpStatus.NOT_FOUND)
                .body(new ErroResponse("NAO_ENCONTRADO", e.getMessage()));
    }

    private static String mensagem(Exception e) {
        if (e instanceof MethodArgumentTypeMismatchException m) {
            return "Valor inválido para " + m.getName() + ": " + m.getValue();
        }
        if (e instanceof MissingServletRequestParameterException m) {
            return "Parâmetro obrigatório ausente: " + m.getParameterName();
        }
        return "Corpo da requisição inválido (JSON malformado, data ou opção desconhecida)";
    }
}
