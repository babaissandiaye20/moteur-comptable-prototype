package com.dmplus.moteurcomptable.ecriture.dto;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Map;

/**
 * Ce que l'application source envoie pour générer les écritures d'un événement.
 * montants : un montant par code de source de valeur de l'événement, ex. { "TIRAGE": 125000000 }.
 */
public record DemandeGenerationDto(
        String codeEvenement,
        LocalDate dateComptable,
        LocalDate dateValeur,
        String libelle,
        String applicationSource,
        String referenceOperationSource,
        String utilisateur,
        Map<String, BigDecimal> montants) {
}
