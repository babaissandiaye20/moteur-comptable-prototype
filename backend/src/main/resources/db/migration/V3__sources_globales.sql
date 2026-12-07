-- Demande du lead (06/12/2026) : les sources de valeur forment un catalogue global,
-- utilisé directement dans les versions. Une source n'appartient plus à un évènement.

-- 1. Codes en double entre évènements : on garde la première source, les lignes de version y sont rattachées.
UPDATE mc_definition_mouvement m
   SET id_source_valeur = g.id_garde
  FROM (SELECT id_source_valeur AS id_doublon,
               MIN(id_source_valeur) OVER (PARTITION BY code) AS id_garde
          FROM mc_source_valeur) g
 WHERE m.id_source_valeur = g.id_doublon AND g.id_doublon <> g.id_garde;

DELETE FROM mc_source_valeur s
 USING mc_source_valeur t
 WHERE s.code = t.code AND s.id_source_valeur > t.id_source_valeur;

-- 2. Plus de lien avec l'évènement (les contraintes qui portent sur la colonne partent avec elle).
ALTER TABLE mc_source_valeur DROP COLUMN id_evenement;

-- 3. Le code est unique dans tout le catalogue.
ALTER TABLE mc_source_valeur ADD CONSTRAINT uq_mc_source_code UNIQUE (code);
