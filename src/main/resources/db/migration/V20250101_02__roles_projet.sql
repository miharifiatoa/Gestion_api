-- Rôles projet + permissions (garde : sur une base fraîche, Hibernate crée
-- role_acteur / role_permissions puis ClientRoleInitializer / seeds s'appliquent)
DO $$ BEGIN
  IF EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'role_acteur')
     AND EXISTS (SELECT 1 FROM information_schema.tables WHERE table_name = 'role_permissions') THEN
    INSERT INTO role_acteur (code, designation_role, description, is_system, niveau_hierarchique, acces_global, include_children)
    VALUES
      ('CHEF_MISSION',           'Chef de mission',          'Pilote plusieurs programmes',              FALSE, 20,  FALSE, TRUE),
      ('COORDINATEUR_PROJET',    'Coordinateur de projet',   'Pilote un programme et ses localisations', FALSE, 30,  FALSE, TRUE),
      ('RESPONSABLE_TECHNIQUE',  'Responsable technique',    'Gère activités et attributs',              FALSE, 40,  FALSE, TRUE),
      ('AGENT_TERRAIN',          'Agent de terrain',         'Saisie bénéficiaires et valeurs',          FALSE, 80,  FALSE, TRUE),
      ('RESPONSABLE_FINANCIER',  'Responsable financier',    'Lecture programmes + gestion paiements',   FALSE, 30,  FALSE, TRUE),
      ('SUPERVISEUR_SE',         'Superviseur suivi-éval.',  'Lecture complète, analytics',              FALSE, 40,  FALSE, TRUE)
    ON CONFLICT (code) DO NOTHING;
    
    -- Permissions par rôle (exemples)
    WITH r AS (SELECT id_role_acteur, code FROM role_acteur)
    INSERT INTO role_permissions (id_role_acteur, permission)
    SELECT id_role_acteur, p FROM r, (VALUES
      ('CHEF_MISSION', 'PROGRAMME_READ'), ('CHEF_MISSION', 'ACTIVITE_READ'),
      ('CHEF_MISSION', 'BENEFICIAIRE_READ'), ('CHEF_MISSION', 'ANALYTICS_READ'),
      ('CHEF_MISSION', 'EXPORT_CSV'), ('CHEF_MISSION', 'ACTEUR_READ'),
    
      ('COORDINATEUR_PROJET', 'PROGRAMME_READ'), ('COORDINATEUR_PROJET', 'ACTIVITE_READ'),
      ('COORDINATEUR_PROJET', 'ACTIVITE_WRITE'), ('COORDINATEUR_PROJET', 'BENEFICIAIRE_READ'),
      ('COORDINATEUR_PROJET', 'BENEFICIAIRE_WRITE'), ('COORDINATEUR_PROJET', 'GROUPEMENT_READ'),
      ('COORDINATEUR_PROJET', 'VALEUR_READ'), ('COORDINATEUR_PROJET', 'VALEUR_WRITE'),
      ('COORDINATEUR_PROJET', 'IMPORT_EXCEL'), ('COORDINATEUR_PROJET', 'EXPORT_CSV'),
    
      ('RESPONSABLE_TECHNIQUE', 'ACTIVITE_READ'), ('RESPONSABLE_TECHNIQUE', 'ACTIVITE_WRITE'),
      ('RESPONSABLE_TECHNIQUE', 'ATTRIBUT_READ'), ('RESPONSABLE_TECHNIQUE', 'ATTRIBUT_WRITE'),
      ('RESPONSABLE_TECHNIQUE', 'VALEUR_READ'), ('RESPONSABLE_TECHNIQUE', 'VALEUR_WRITE'),
      ('RESPONSABLE_TECHNIQUE', 'IMPORT_EXCEL'),
    
      ('AGENT_TERRAIN', 'BENEFICIAIRE_READ'), ('AGENT_TERRAIN', 'BENEFICIAIRE_WRITE'),
      ('AGENT_TERRAIN', 'VALEUR_READ'), ('AGENT_TERRAIN', 'VALEUR_WRITE'),
      ('AGENT_TERRAIN', 'LOCALISATION_READ'),
    
      ('RESPONSABLE_FINANCIER', 'PROGRAMME_READ'), ('RESPONSABLE_FINANCIER', 'TARIF_READ'),
      ('RESPONSABLE_FINANCIER', 'COMMANDE_READ'), ('RESPONSABLE_FINANCIER', 'COMMANDE_WRITE'),
      ('RESPONSABLE_FINANCIER', 'PAIEMENT_WRITE'), ('RESPONSABLE_FINANCIER', 'LICENCE_READ'),
      ('RESPONSABLE_FINANCIER', 'AUDIT_READ'), ('RESPONSABLE_FINANCIER', 'EXPORT_CSV'),
    
      ('SUPERVISEUR_SE', 'PROGRAMME_READ'), ('SUPERVISEUR_SE', 'ACTIVITE_READ'),
      ('SUPERVISEUR_SE', 'BENEFICIAIRE_READ'), ('SUPERVISEUR_SE', 'GROUPEMENT_READ'),
      ('SUPERVISEUR_SE', 'LOCALISATION_READ'), ('SUPERVISEUR_SE', 'VALEUR_READ'),
      ('SUPERVISEUR_SE', 'ANALYTICS_READ'), ('SUPERVISEUR_SE', 'EXPORT_CSV')
    ) AS x(code, p)
    WHERE r.code = x.code
    ON CONFLICT DO NOTHING;
  END IF;
END $$;
