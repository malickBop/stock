package sn.masae.gcm.domain.repository;

import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import sn.masae.gcm.domain.entity.*;
import sn.masae.gcm.domain.enums.*;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.*;

/** Accès aux données des pièces jointes de la GED (Spring Data JPA). */
public interface PieceJointeRepository extends JpaRepository<PieceJointe, Long> {
    List<PieceJointe> findByDocumentIdOrderByCreatedAtAsc(Long documentId);
    List<PieceJointe> findByMouvementIdOrderByCreatedAtAsc(Long mouvementId);
    boolean existsByDocumentIdAndTypePiece(Long documentId, TypePieceJointe typePiece);
}
