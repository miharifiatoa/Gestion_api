-- Évolutions du LOT 2 (fiabilité) :
--   - paiement.ref_transaction : rapprochement serveur PayPal (montant réellement capturé)
--   - media_traitement.demarre_le : réservation d'une tâche par un worker (reprise des bloqués)
--   - index media_traitement (id_media, statut) : finalizeIfDone compte par média
--     (annotation @Index ajoutée cette itération — absente des bases existantes)
-- Les index paiement (statut, fournisseur, cree_le) et commande_ligne (idMedia)
-- existaient déjà via les annotations des entités.
-- Garde par table : sur une base fraîche, Hibernate (DDL_AUTO=update en dev) crée
-- déjà ces colonnes/index depuis les entités ; la migration ne s'applique qu'aux
-- bases existantes.
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'paiement') THEN
    ALTER TABLE paiement ADD COLUMN IF NOT EXISTS ref_transaction VARCHAR(255);
  END IF;

  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'media_traitement') THEN
    ALTER TABLE media_traitement ADD COLUMN IF NOT EXISTS demarre_le TIMESTAMP;
    CREATE INDEX IF NOT EXISTS ix_media_traitement_media_statut ON media_traitement (id_media, statut);
    -- Tâches RUNNING au moment de la migration = interrompues par un ancien
    -- worker (colonne demarre_le absente) : remises en file pour reprise.
    UPDATE media_traitement SET statut = 'PENDING', demarre_le = NULL WHERE statut = 'RUNNING';
  END IF;
END $$;
