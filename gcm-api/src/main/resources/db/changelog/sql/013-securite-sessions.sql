--liquibase formatted sql

--changeset gcm:013-securite-sessions
-- Version des jetons : l'incrémenter invalide toutes les connexions ouvertes de l'utilisateur (déconnexion, changement de mot de passe).
ALTER TABLE utilisateur ADD COLUMN version_jeton INTEGER NOT NULL DEFAULT 0;
-- Mot de passe initial ou réinitialisé par l'administrateur : à changer à la prochaine connexion.
ALTER TABLE utilisateur ADD COLUMN mot_de_passe_a_changer BOOLEAN NOT NULL DEFAULT FALSE;
