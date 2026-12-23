package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.cim.RegistroCim;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

public interface RegistroCimRepository extends JpaRepository<RegistroCim, Long> {

    /** Versão vigente do mês. */
    Optional<RegistroCim> findFirstByMesReferenciaOrderByVersaoDesc(LocalDate mesReferencia);

    List<RegistroCim> findByMesReferenciaBetweenOrderByMesReferenciaAscVersaoAsc(LocalDate inicio, LocalDate fim);
}
