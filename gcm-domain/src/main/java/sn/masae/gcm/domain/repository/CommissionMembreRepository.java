package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import sn.masae.gcm.domain.entity.*;
import sn.masae.gcm.domain.enums.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Accès aux données des membres des commissions (Spring Data JPA). */
public interface CommissionMembreRepository extends JpaRepository<CommissionMembre, Long> {
    List<CommissionMembre> findByActeurId(Long acteurId);
}
