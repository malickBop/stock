--liquibase formatted sql

--changeset gcm:006-documents-verification
CREATE TABLE mouvement_document_verification (
    mouvement_id  BIGINT       NOT NULL REFERENCES mouvement (id) ON DELETE CASCADE,
    rang          INTEGER      NOT NULL,
    libelle       VARCHAR(255) NOT NULL,
    reference     VARCHAR(255),
    PRIMARY KEY (mouvement_id, rang)
);
