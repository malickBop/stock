package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import sn.masae.gcm.domain.entity.*;
import sn.masae.gcm.domain.enums.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Accès aux données des réformes (Spring Data JPA). */
public interface ReformeRepository extends JpaRepository<Reforme, Long> {
    List<Reforme> findByStructureIdInAndExerciceIdOrderByDatePropositionDesc(Collection<Long> structureIds, Long exerciceId);
    long countByExerciceId(Long exerciceId);
}
