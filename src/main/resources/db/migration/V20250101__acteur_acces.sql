-- Périmètre d'accès au niveau ACTEUR (Option B)
-- Le périmètre effectif = role.acces ∪ acteur.acces (sauf accesGlobal)
-- Garde : sur une base fraîche, Hibernate créera la table via l'entité
-- ActeurAcces ; la migration ne s'applique qu'aux bases existantes.
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'acteur') THEN
    CREATE TABLE IF NOT EXISTS acteur_acces (
        id_acces        BIGSERIAL PRIMARY KEY,
        id_acteur       BIGINT NOT NULL REFERENCES acteur(id_acteur) ON DELETE CASCADE,
        type_acces      VARCHAR(20) NOT NULL
                        CHECK (type_acces IN ('PROGRAMME','LOCALISATION','GROUPEMENT','NIVEAU','ACTIVITE')),
        id_cible        BIGINT NOT NULL,
        inclure_enfants BOOLEAN NOT NULL DEFAULT TRUE,
        accorde_le      TIMESTAMP NOT NULL DEFAULT NOW(),
        accorde_par     BIGINT REFERENCES acteur(id_acteur),
        CONSTRAINT uk_acteur_acces UNIQUE (id_acteur, type_acces, id_cible)
    );
    CREATE INDEX IF NOT EXISTS ix_acteur_acces_acteur ON acteur_acces(id_acteur);
    CREATE INDEX IF NOT EXISTS ix_acteur_acces_type   ON acteur_acces(type_acces, id_cible);
  END IF;
END $$;
