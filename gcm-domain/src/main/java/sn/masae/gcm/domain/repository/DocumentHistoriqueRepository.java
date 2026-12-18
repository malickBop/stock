package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import sn.masae.gcm.domain.entity.*;
import sn.masae.gcm.domain.enums.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Accès aux données des historiques des documents réglementaires (Spring Data JPA). */
public interface DocumentHistoriqueRepository extends JpaRepository<DocumentHistorique, Long> {
    List<DocumentHistorique> findByDocumentIdOrderByDateActionAsc(Long documentId);
}
