-- Catégories thématiques et natures des médias (garde : base fraîche → Hibernate crée la table)
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'media_taxon') THEN
    INSERT INTO media_taxon (axe, code, libelle, ordre, actif) VALUES
      ('CATEGORIE', 'AGRONOMIE',    'Agronomie',              10, TRUE),
      ('CATEGORIE', 'SOCIO_CULT',   'Socio-culturel',         20, TRUE),
      ('CATEGORIE', 'BIODIVERSITE', 'Biodiversité du Sud',    30, TRUE),
      ('CATEGORIE', 'AUTRE',        'Autre',                  99, TRUE)
    ON CONFLICT (axe, code) DO NOTHING;
    
    INSERT INTO media_taxon (axe, code, libelle, ordre, actif) VALUES
      ('NATURE', 'PAYSAGE',     'Paysage',      10, TRUE),
      ('NATURE', 'PORTRAIT',    'Portrait',     20, TRUE),
      ('NATURE', 'FAUNE',       'Faune',        30, TRUE),
      ('NATURE', 'FLORE',       'Flore',        40, TRUE),
      ('NATURE', 'SCENE_VIE',   'Scène de vie', 50, TRUE),
      ('NATURE', 'OBJET',       'Objet / artefact', 60, TRUE),
      ('NATURE', 'DOCUMENT',    'Document',     70, TRUE)
    ON CONFLICT (axe, code) DO NOTHING;
  END IF;
END $$;
