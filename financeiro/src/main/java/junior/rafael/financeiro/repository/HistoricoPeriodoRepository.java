package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.periodo.HistoricoPeriodo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistoricoPeriodoRepository extends JpaRepository<HistoricoPeriodo, Long> {

    List<HistoricoPeriodo> findAllByOrderByRegistradoEmDescIdDesc();
}
