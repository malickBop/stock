package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.masae.gcm.domain.entity.RepriseEtat;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Accès aux données des reprises des états antérieurs (Spring Data JPA). */
public interface RepriseEtatRepository extends JpaRepository<RepriseEtat, Long> {
    List<RepriseEtat> findByStructureIdInOrderByIdDesc(Collection<Long> structureIds);

    Optional<RepriseEtat> findFirstByStructureIdAndSha256AndStatut(Long structureId, String sha256, RepriseEtat.Statut statut);
}
