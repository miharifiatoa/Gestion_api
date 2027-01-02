-- F-07 : version de jeton par acteur. Un changement de mot de passe incrémente
-- la valeur ; les JWT émis avant (claim tv antérieur) sont refusés par le filtre.
-- Garde par table : sur une base fraîche, Hibernate (DDL_AUTO=update en dev) crée
-- déjà la colonne depuis l'entité ; la migration ne s'applique qu'aux bases
-- existantes (Flyway s'exécute AVANT Hibernate au démarrage).
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'acteur')
     AND NOT EXISTS (SELECT 1 FROM information_schema.columns
                     WHERE table_name = 'acteur' AND column_name = 'token_version') THEN
    ALTER TABLE acteur ADD COLUMN token_version INTEGER NOT NULL DEFAULT 0;
  END IF;
END $$;
