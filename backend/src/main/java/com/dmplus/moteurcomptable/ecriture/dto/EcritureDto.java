package com.dmplus.moteurcomptable.ecriture.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;

/** Une écriture telle que l'écran l'affiche : en-tête, version et définition utilisées, mouvements et contrôle d'équilibre. */
public record EcritureDto(Long id, String reference, String codeJournal, String codeEvenement, String libelleEvenement,
                          Long idEvenementVersion, int numeroVersion, Long idDefinitionEcriture, String libelleDefinition,
                          String applicationSource, String referenceOperationSource,
                          LocalDate dateComptable, LocalDate dateValeur, String libelle,
                          BigDecimal montantSource, String codeDevise, String statut,
                          String creePar, OffsetDateTime dateCreation, String validePar, OffsetDateTime dateValidation,
                          BigDecimal totalDebit, BigDecimal totalCredit, Map<String, BigDecimal> ecartsParDevise,
                          boolean equilibree, List<MouvementDto> mouvements) {

    public record MouvementDto(int numeroLigne, String compteGeneral, String sens,
                               BigDecimal montantDebit, BigDecimal montantCredit, String codeDevise) {}
}
