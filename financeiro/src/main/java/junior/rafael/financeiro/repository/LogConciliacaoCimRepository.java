package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.cim.LogConciliacaoCim;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface LogConciliacaoCimRepository extends JpaRepository<LogConciliacaoCim, Long> {

    List<LogConciliacaoCim> findByMesReferenciaBetweenOrderByRegistradoEmDescIdDesc(LocalDate inicio, LocalDate fim);
}
