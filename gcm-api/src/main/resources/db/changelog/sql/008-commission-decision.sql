--liquibase formatted sql

--changeset gcm:008-commission-decision
ALTER TABLE commission ADD COLUMN decision_nom_fichier VARCHAR(200);
ALTER TABLE commission ADD COLUMN decision_content_type VARCHAR(100);
ALTER TABLE commission ADD COLUMN decision_sha256 VARCHAR(64);
ALTER TABLE commission ADD COLUMN decision_chemin VARCHAR(500);
