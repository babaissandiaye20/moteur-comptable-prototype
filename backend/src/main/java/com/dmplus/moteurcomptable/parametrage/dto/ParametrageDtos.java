package com.dmplus.moteurcomptable.parametrage.dto;

import com.dmplus.moteurcomptable.parametrage.entity.StatutReferentiel;
import com.dmplus.moteurcomptable.shared.entity.Sens;

import java.time.LocalDate;
import java.util.List;

/** Les corps des requêtes de paramétrage. */
public final class ParametrageDtos {

    private ParametrageDtos() {
    }

    /** idParent vide : rubrique de premier niveau. idJournaux : les journaux où la rubrique apparaît. */
    public record RubriqueDto(Long idParent, String code, String libelle, String description, List<Long> idJournaux,
                              List<Long> idComptes) {}
    public record ComptesDto(List<Long> idComptes) {}
    public record JournauxDto(List<Long> idJournaux) {}
    public record EvenementDto(Long idRubrique, String code, String libelle, String description) {}
    public record CompteDto(String numero, String libelle) {}
    public record JournalDto(String code, String libelle) {}
    public record SourceValeurDto(String code, String libelle, String description) {}
    public record StatutDto(StatutReferentiel statut) {}

    /** Une version saisie : ses dates et ses écritures, chacune avec ses mouvements. */
    public record VersionDto(Long idEvenement, LocalDate dateDebutValidite, LocalDate dateFinValidite,
                             String commentaire, String utilisateur, List<DefinitionSaisie> definitions) {}
    public record DefinitionSaisie(String libelle, Long idJournal, List<MouvementSaisi> mouvements) {}
    public record MouvementSaisi(String compteGeneral, Sens sens, Long idSourceValeur, String formule, String codeDevise) {}

    /** Une étape du circuit : TRANSMETTRE, VERIFIER, REJETER, ACTIVER, EXPIRER, DESACTIVER, REMETTRE_EN_BROUILLON. */
    /** cloturerPrecedente : à l'activation, clore la version active précédente la veille du début de celle-ci. */
    public record DateFinDto(java.time.LocalDate dateFin, String commentaire, String utilisateur) {}

    public record TransitionDto(String action, String commentaire, String utilisateur, Boolean cloturerPrecedente) {}
}
