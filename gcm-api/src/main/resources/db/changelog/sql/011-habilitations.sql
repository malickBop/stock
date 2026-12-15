--liquibase formatted sql

--changeset gcm:011-habilitations
CREATE TABLE habilitation_retiree (
    id              BIGSERIAL PRIMARY KEY,
    role            VARCHAR(40)  NOT NULL,
    fonctionnalite  VARCHAR(40)  NOT NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      TIMESTAMPTZ  NOT NULL DEFAULT now(),
    created_by      VARCHAR(100),
    updated_at      TIMESTAMPTZ,
    updated_by      VARCHAR(100),
    CONSTRAINT uq_habilitation_retiree UNIQUE (role, fonctionnalite)
);
