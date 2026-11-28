--liquibase formatted sql

--changeset gcm:007-commission-trois-membres
ALTER TABLE commission_membre DROP CONSTRAINT IF EXISTS commission_membre_role_commission_check;
ALTER TABLE commission_membre ADD CONSTRAINT ck_cm_role
    CHECK (role_commission IN ('PRESIDENT','COMPTABLE_MATIERES','PERSONNE_RESSOURCE','SUPPLEANT','MEMBRE'));
CREATE UNIQUE INDEX ux_cm_comptable ON commission_membre (commission_id) WHERE role_commission = 'COMPTABLE_MATIERES';
CREATE UNIQUE INDEX ux_cm_ressource ON commission_membre (commission_id) WHERE role_commission = 'PERSONNE_RESSOURCE';
