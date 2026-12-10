package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.conta.Conta;
import junior.rafael.financeiro.domain.conta.StatusConta;
import junior.rafael.financeiro.domain.conta.TipoConta;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ContaRepository extends JpaRepository<Conta, Long> {

    Optional<Conta> findByCodigo(String codigo);

    List<Conta> findAllByOrderByCodigo();

    List<Conta> findAllByTipoAndStatusOrderByCodigo(TipoConta tipo, StatusConta status);

    boolean existsByPai(Conta pai);
}
