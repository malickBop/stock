--liquibase formatted sql

--changeset gcm:009-retour-prevu-facultatif
ALTER TABLE mouvement DROP CONSTRAINT ck_mvt_sortie_prov;
