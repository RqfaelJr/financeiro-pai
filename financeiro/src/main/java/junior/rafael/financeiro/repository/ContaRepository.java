package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.conta.Conta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ContaRepository extends JpaRepository<Conta, Long> {

    Optional<Conta> findByCodigo(String codigo);
}
