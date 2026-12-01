package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.lancamento.Lancamento;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface LancamentoRepository extends JpaRepository<Lancamento, Long> {

    boolean existsByIdExterno(String idExterno);

    List<Lancamento> findAllByOrderByDataDescIdDesc();
}
