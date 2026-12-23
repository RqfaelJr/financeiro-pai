package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.lancamento.Lancamento;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface LancamentoRepository extends JpaRepository<Lancamento, Long>, JpaSpecificationExecutor<Lancamento> {

    boolean existsByIdExterno(String idExterno);

    long countByDataBetween(LocalDate inicio, LocalDate fim);

    Optional<Lancamento> findByIdExterno(String idExterno);

    List<Lancamento> findAllByOrderByDataDescIdDesc();

    boolean existsByEstornoDe(Lancamento original);
}
