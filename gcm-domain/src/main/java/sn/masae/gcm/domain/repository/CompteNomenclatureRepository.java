package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import sn.masae.gcm.domain.entity.*;
import sn.masae.gcm.domain.enums.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Accès aux données des comptes de la nomenclature (Spring Data JPA). */
public interface CompteNomenclatureRepository extends JpaRepository<CompteNomenclature, Long> {
    Optional<CompteNomenclature> findByNumeroComplet(String numeroComplet);
    List<CompteNomenclature> findAllByOrderByNumeroCompletAsc();
}
