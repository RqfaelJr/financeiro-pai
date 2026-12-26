package junior.rafael.financeiro.importacao;

import junior.rafael.financeiro.domain.importacao.RegistroImportacao;
import junior.rafael.financeiro.domain.importacao.RegistroImportacao.Formato;
import junior.rafael.financeiro.domain.importacao.RegistroImportacao.Status;
import junior.rafael.financeiro.repository.RegistroImportacaoRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Histórico de importações (append-only). Cada importação efetiva vira uma linha — concluída ou recusada. As
 * importações rodam nas próprias transações (TransactionTemplate) e já terminaram quando o registro é salvo, então a
 * recusa fica gravada mesmo com a importação desfeita. Prévias não entram.
 */
@Service
@RequiredArgsConstructor
public class HistoricoImportacaoService {

    private final RegistroImportacaoRepository repository;

    public record Registro(Long id, String formato, String escopo, String nomeArquivo, String status, String resumo,
                           LocalDateTime registradoEm) {
    }

    /**
     * Executa a importação e registra o resultado. escopo e resumo saem do resultado (o escopo do pacote JSON depende
     * do conteúdo); na recusa, o resumo é a mensagem do erro e a exceção segue para quem chamou.
     */
    public <T> T registrar(Formato formato, String nomeArquivo, boolean simular, Supplier<T> importacao,
                           String escopoNaRecusa, Function<T, String> escopo, Function<T, String> resumo) {
        if (simular) {
            return importacao.get();
        }
        T resultado;
        try {
            resultado = importacao.get();
        } catch (RuntimeException e) {
            salvar(new RegistroImportacao(formato, escopoNaRecusa, nomeArquivo, Status.RECUSADA,
                    e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()));
            throw e;
        }
        salvar(new RegistroImportacao(formato, escopo.apply(resultado), nomeArquivo, Status.CONCLUIDA,
                resumo.apply(resultado)));
        return resultado;
    }

    private void salvar(RegistroImportacao registro) {
        repository.save(registro);
    }

    @Transactional(readOnly = true)
    public List<Registro> listar() {
        return repository.findAllByOrderByRegistradoEmDescIdDesc().stream()
                .map(r -> new Registro(r.getId(), r.getFormato().name(), r.getEscopo(), r.getNomeArquivo(),
                        r.getStatus().name(), r.getResumo(), r.getRegistradoEm()))
                .toList();
    }
}
