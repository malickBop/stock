package sn.masae.gcm.common.exception;

/** Erreur métier « ressource introuvable » (réponse HTTP 404). */
public class NotFoundException extends BusinessException {

    public NotFoundException(String entite, Object id) {
        super(ErrorCode.RESSOURCE_INTROUVABLE, entite + " introuvable : " + id);
    }
}
