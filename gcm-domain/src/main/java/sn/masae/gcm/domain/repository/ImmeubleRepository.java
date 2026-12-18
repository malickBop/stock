package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import sn.masae.gcm.domain.entity.*;
import sn.masae.gcm.domain.enums.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Accès aux données des immeubles (patrimoine immobilier) (Spring Data JPA). */
public interface ImmeubleRepository extends JpaRepository<Immeuble, Long> {
    List<Immeuble> findByStructureIdInAndTypeImmeubleOrderByReferenceAsc(Collection<Long> structureIds, TypeImmeuble type);
    List<Immeuble> findByStructureIdInOrderByReferenceAsc(Collection<Long> structureIds);

    boolean existsByCompteId(Long compteId);
}
