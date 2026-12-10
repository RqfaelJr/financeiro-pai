package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.lancamento.Lancamento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface LancamentoRepository extends JpaRepository<Lancamento, Long> {

    boolean existsByIdExterno(String idExterno);

    Optional<Lancamento> findByIdExterno(String idExterno);

    List<Lancamento> findAllByOrderByDataDescIdDesc();

    boolean existsByEstornoDe(Lancamento original);
}
