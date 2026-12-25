--liquibase formatted sql

--changeset gcm:012-fiche-inventaire-detenteur
-- Détenteur concerné par une fiche d'inventaire individuel contradictoire (modèle n°13).
ALTER TABLE document_reglementaire ADD COLUMN detenteur_id BIGINT REFERENCES acteur (id);
-- Détenteur de chaque bien figé à l'ouverture du recensement.
ALTER TABLE recensement_ligne ADD COLUMN detenteur_id BIGINT REFERENCES acteur (id);
ALTER TABLE recensement_ligne ADD COLUMN qte_detenteur NUMERIC(18, 3);
UPDATE recensement_ligne rl SET detenteur_id = b.detenteur_id, qte_detenteur = b.qte_service
FROM bien b WHERE b.id = rl.bien_id AND b.detenteur_id IS NOT NULL;
