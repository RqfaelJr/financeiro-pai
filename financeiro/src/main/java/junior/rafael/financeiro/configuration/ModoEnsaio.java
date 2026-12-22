package junior.rafael.financeiro.configuration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Modo ensaio (scf.ensaio / variável de ambiente SCF_ENSAIO=true): desliga a trava de data do fechamento para ensaiar
 * meses ainda em andamento. Fica visível no "Sobre o Sistema" e na pré-validação; nunca ligar no banco de uso.
 */
@Component
public class ModoEnsaio {

    private final boolean ativo;

    public ModoEnsaio(@Value("${scf.ensaio:false}") boolean ativo) {
        this.ativo = ativo;
    }

    public boolean ativo() {
        return ativo;
    }
}
