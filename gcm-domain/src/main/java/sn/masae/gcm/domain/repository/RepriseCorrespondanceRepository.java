package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.masae.gcm.domain.entity.RepriseCorrespondance;

import java.util.Optional;

/** Accès aux données des correspondances mémorisées des reprises (libellé → compte) (Spring Data JPA). */
public interface RepriseCorrespondanceRepository extends JpaRepository<RepriseCorrespondance, Long> {
    Optional<RepriseCorrespondance> findByDesignationNormalisee(String designationNormalisee);
}
