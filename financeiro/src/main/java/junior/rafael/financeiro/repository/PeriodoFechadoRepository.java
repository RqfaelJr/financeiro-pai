package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.periodo.PeriodoFechado;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface PeriodoFechadoRepository extends JpaRepository<PeriodoFechado, Long> {

    boolean existsByCompetencia(LocalDate competencia);

    Optional<PeriodoFechado> findByCompetencia(LocalDate competencia);

    boolean existsByCompetenciaAfter(LocalDate competencia);

    List<PeriodoFechado> findAllByOrderByCompetencia();
}
