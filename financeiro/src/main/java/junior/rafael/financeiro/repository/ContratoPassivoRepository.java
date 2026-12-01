package junior.rafael.financeiro.repository;

import junior.rafael.financeiro.domain.contrato.ContratoPassivo;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ContratoPassivoRepository extends JpaRepository<ContratoPassivo, Long> {

    boolean existsByNumeroContrato(String numeroContrato);
}
