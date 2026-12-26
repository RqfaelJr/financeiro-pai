package junior.rafael.financeiro.configuration;

import junior.rafael.financeiro.domain.conta.TipoConta;
import junior.rafael.financeiro.domain.conta.TitulosSinteticas;
import junior.rafael.financeiro.repository.ContaRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Na subida, troca o rótulo genérico "Grupo X" das contas sintéticas já gravadas pelo título oficial do PCF quando ele
 * existir (ex.: 1.1.3 → Contas Transitórias Operacionais). Idempotente; títulos editados à mão não são tocados.
 */
@Component
@RequiredArgsConstructor
public class AjusteTitulosSinteticas implements ApplicationRunner {

    private final ContaRepository contaRepository;

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        contaRepository.findAll().stream()
                .filter(c -> c.getTipo() == TipoConta.SINTETICA && c.getTitulo().equals("Grupo " + c.getCodigo()))
                .filter(c -> !TitulosSinteticas.de(c.getCodigo()).startsWith("Grupo "))
                .forEach(c -> c.setTitulo(TitulosSinteticas.de(c.getCodigo())));
    }
}
