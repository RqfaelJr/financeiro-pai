package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.periodo.HistoricoPeriodo;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface HistoricoPeriodoRepository extends JpaRepository<HistoricoPeriodo, Long> {

    List<HistoricoPeriodo> findAllByOrderByRegistradoEmDescIdDesc();

    List<HistoricoPeriodo> findByCompetenciaBetweenOrderByRegistradoEmAscIdAsc(LocalDate inicio, LocalDate fim);

    boolean existsByProtocolo(String protocolo);
}
