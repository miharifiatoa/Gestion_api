-- F-07 : version de jeton par acteur. Un changement de mot de passe incrémente
-- la valeur ; les JWT émis avant (claim tv antérieur) sont refusés par le filtre.
ALTER TABLE acteur ADD COLUMN IF NOT EXISTS token_version INTEGER NOT NULL DEFAULT 0;
