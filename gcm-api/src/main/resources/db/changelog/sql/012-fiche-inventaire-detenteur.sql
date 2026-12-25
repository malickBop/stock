--liquibase formatted sql

--changeset gcm:012-fiche-inventaire-detenteur
-- Détenteur concerné par une fiche d'inventaire individuel contradictoire (modèle n°13).
ALTER TABLE document_reglementaire ADD COLUMN detenteur_id BIGINT REFERENCES acteur (id);
-- Détenteur de chaque bien figé à l'ouverture du recensement.
ALTER TABLE recensement_ligne ADD COLUMN detenteur_id BIGINT REFERENCES acteur (id);
UPDATE recensement_ligne rl SET detenteur_id = b.detenteur_id FROM bien b WHERE b.id = rl.bien_id;
