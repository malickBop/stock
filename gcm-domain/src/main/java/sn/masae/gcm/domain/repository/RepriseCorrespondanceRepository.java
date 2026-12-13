package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.masae.gcm.domain.entity.RepriseCorrespondance;

import java.util.Optional;

public interface RepriseCorrespondanceRepository extends JpaRepository<RepriseCorrespondance, Long> {
    Optional<RepriseCorrespondance> findByDesignationNormalisee(String designationNormalisee);
}
