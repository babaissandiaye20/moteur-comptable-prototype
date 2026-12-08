-- Lien entre les rubriques et les comptes (demande du lead du 08/12/2026).
-- Une rubrique a plusieurs comptes, un compte sert à plusieurs rubriques. Une sous-rubrique reçoit les comptes de
-- ses parents, comme les journaux : l'arbre joue le rôle de la clé rubrique × classe × catégorie du simulateur,
-- et le niveau parent celui de « Toutes ».
CREATE TABLE mc_rubrique_compte (
    id_rubrique BIGINT NOT NULL REFERENCES mc_rubrique(id_rubrique),
    id_compte BIGINT NOT NULL REFERENCES mc_compte(id_compte),
    PRIMARY KEY (id_rubrique, id_compte)
);
CREATE INDEX idx_mc_rubrique_compte_compte ON mc_rubrique_compte(id_compte);
