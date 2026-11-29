package com.dmplus.moteurcomptable.parametrage.entity;

import java.util.Set;

/**
 * Le circuit d'une version d'événement :
 * BROUILLON → TRANSMIS → VERIFIE → ACTIF → EXPIRE ou DESACTIVE.
 * Une version transmise ou vérifiée peut être REJETEE ; une version rejetée repasse en BROUILLON pour correction.
 */
public enum StatutVersion {
    BROUILLON, TRANSMIS, VERIFIE, ACTIF, EXPIRE, DESACTIVE, REJETE;

    public boolean peutPasserA(StatutVersion cible) {
        return switch (this) {
            case BROUILLON -> cible == TRANSMIS;
            case TRANSMIS -> Set.of(VERIFIE, REJETE).contains(cible);
            case VERIFIE -> Set.of(ACTIF, REJETE).contains(cible);
            case ACTIF -> Set.of(EXPIRE, DESACTIVE).contains(cible);
            case REJETE -> cible == BROUILLON;
            case EXPIRE, DESACTIVE -> false;
        };
    }
}
