package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import sn.masae.gcm.domain.entity.*;
import sn.masae.gcm.domain.enums.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Accès aux données des seuils réglementaires (commission de réception) (Spring Data JPA). */
public interface SeuilReglementaireRepository extends JpaRepository<SeuilReglementaire, Long> {
    Optional<SeuilReglementaire> findByCode(String code);
    Optional<SeuilReglementaire> findFirstByTypeService(TypeService typeService);
}
