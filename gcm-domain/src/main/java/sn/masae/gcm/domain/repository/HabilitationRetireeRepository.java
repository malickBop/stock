package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import sn.masae.gcm.domain.entity.HabilitationRetiree;

/** Accès aux données des fonctionnalités retirées aux profils (Spring Data JPA). */
public interface HabilitationRetireeRepository extends JpaRepository<HabilitationRetiree, Long> {
}
