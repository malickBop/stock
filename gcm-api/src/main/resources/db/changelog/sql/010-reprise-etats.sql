--liquibase formatted sql

--changeset gcm:010-reprise-etats
CREATE TABLE reprise_etat (
    id              BIGSERIAL PRIMARY KEY,
    structure_id    BIGINT NOT NULL REFERENCES structure (id),
    nom_fichier     VARCHAR(255) NOT NULL,
    taille          BIGINT NOT NULL,
    sha256          VARCHAR(64) NOT NULL,
    chemin_stockage VARCHAR(500) NOT NULL,
    statut          VARCHAR(20) NOT NULL DEFAULT 'ANALYSE' CHECK (statut IN ('ANALYSE','INTEGREE')),
    mouvement_id    BIGINT REFERENCES mouvement (id),
    nb_articles     INTEGER,
    montant_total   NUMERIC(18,2),
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ,
    updated_by      VARCHAR(100)
);
CREATE INDEX ix_reprise_structure ON reprise_etat (structure_id);

CREATE TABLE reprise_correspondance (
    id                      BIGSERIAL PRIMARY KEY,
    designation_normalisee  VARCHAR(255) NOT NULL UNIQUE,
    compte_id               BIGINT NOT NULL REFERENCES compte_nomenclature (id) ON DELETE CASCADE,
    version                 BIGINT       NOT NULL DEFAULT 0,
    created_at              TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by              VARCHAR(100),
    updated_at              TIMESTAMPTZ,
    updated_by              VARCHAR(100)
);

CREATE UNIQUE INDEX ux_reprise_integree ON reprise_etat (structure_id, sha256) WHERE statut = 'INTEGREE';
