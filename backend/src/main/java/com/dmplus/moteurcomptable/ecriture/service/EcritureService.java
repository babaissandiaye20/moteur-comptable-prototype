package com.dmplus.moteurcomptable.ecriture.service;

import com.dmplus.moteurcomptable.ecriture.dto.DemandeGenerationDto;
import com.dmplus.moteurcomptable.ecriture.dto.EcritureDto;
import com.dmplus.moteurcomptable.ecriture.entity.EcritureComptable;
import com.dmplus.moteurcomptable.ecriture.entity.MouvementComptable;
import com.dmplus.moteurcomptable.ecriture.entity.StatutEcriture;
import com.dmplus.moteurcomptable.ecriture.repository.EcritureComptableRepository;
import com.dmplus.moteurcomptable.parametrage.entity.DefinitionEcriture;
import com.dmplus.moteurcomptable.parametrage.entity.DefinitionMouvement;
import com.dmplus.moteurcomptable.parametrage.entity.Evenement;
import com.dmplus.moteurcomptable.parametrage.entity.EvenementVersion;
import com.dmplus.moteurcomptable.parametrage.entity.SourceValeur;
import com.dmplus.moteurcomptable.parametrage.entity.StatutReferentiel;
import com.dmplus.moteurcomptable.parametrage.entity.StatutVersion;
import com.dmplus.moteurcomptable.parametrage.repository.EvenementRepository;
import com.dmplus.moteurcomptable.parametrage.repository.EvenementVersionRepository;
import com.dmplus.moteurcomptable.parametrage.repository.JournalRepository;
import com.dmplus.moteurcomptable.parametrage.repository.SourceValeurRepository;
import com.dmplus.moteurcomptable.shared.entity.Sens;
import com.dmplus.moteurcomptable.shared.exception.MoteurException;
import com.dmplus.moteurcomptable.shared.service.Formule;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La génération, comme dans la maquette du lead : le moteur prend la version ACTIVE à la date comptable,
 * produit une écriture par définition, applique les formules et refuse tout déséquilibre.
 * Tout se fait dans une transaction : toutes les écritures de l'événement sont enregistrées, ou aucune.
 */
@Service
@Transactional
public class EcritureService {

    private final EvenementRepository evenements;
    private final EvenementVersionRepository versions;
    private final SourceValeurRepository sources;
    private final EcritureComptableRepository ecritures;
    private final JournalRepository journaux;

    public EcritureService(EvenementRepository evenements, EvenementVersionRepository versions,
                           SourceValeurRepository sources, EcritureComptableRepository ecritures, JournalRepository journaux) {
        this.evenements = evenements;
        this.versions = versions;
        this.sources = sources;
        this.ecritures = ecritures;
        this.journaux = journaux;
    }

    public List<EcritureDto> generer(DemandeGenerationDto d) {
        if (d == null || d.codeEvenement() == null || d.codeEvenement().isBlank()) {
            throw new MoteurException("CHAMP_REQUIS", "Indiquez l'événement");
        }
        if (d.dateComptable() == null) {
            throw new MoteurException("CHAMP_REQUIS", "La date comptable est obligatoire");
        }
        Evenement e = evenements.findByCode(d.codeEvenement().trim().toUpperCase())
                .orElseThrow(() -> new MoteurException("EVENEMENT_INCONNU", "L'événement « " + d.codeEvenement() + " » n'est pas paramétré"));
        if (e.getStatut() != StatutReferentiel.ACTIF) {
            throw new MoteurException("EVENEMENT_INACTIF", "L'événement " + e.getCode() + " est inactif");
        }
        EvenementVersion v = versions.findByIdEvenementAndStatut(e.getId(), StatutVersion.ACTIF).stream()
                .filter(x -> x.couvre(d.dateComptable()))
                .findFirst()
                .orElseThrow(() -> new MoteurException("VERSION_INTROUVABLE",
                        "Aucune version active pour " + e.getCode() + " au " + d.dateComptable()));
        Map<String, BigDecimal> montants = new HashMap<>();
        if (d.montants() != null) {
            d.montants().forEach((k, val) -> montants.put(k.trim().toUpperCase(), val));
        }
        String auteur = d.utilisateur() == null || d.utilisateur().isBlank() ? "systeme" : d.utilisateur().trim();
        String application = texte(d.applicationSource());
        String referenceOperation = texte(d.referenceOperationSource());
        if (application != null && referenceOperation != null) {
            ecritures.verrouillerOperation(application.length() + ":" + application + "|" + referenceOperation);
            List<EcritureComptable> deja = ecritures.findByApplicationSourceAndReferenceOperationSourceAndStatutNot(
                    application, referenceOperation, StatutEcriture.ANNULEE);
            if (!deja.isEmpty()) {
                throw new MoteurException("OPERATION_DEJA_COMPTABILISEE", "L'opération " + referenceOperation + " de " + application
                        + " est déjà comptabilisée (" + String.join(", ", deja.stream().map(EcritureComptable::getReference).toList())
                        + ") : annulez ces écritures pour la générer de nouveau");
            }
        }

        // On prépare tout avant d'enregistrer : une seule définition fausse et rien n'est écrit.
        List<EcritureComptable> preparees = new ArrayList<>();
        for (DefinitionEcriture def : v.getDefinitions()) {
            if (def.getStatut() != StatutReferentiel.ACTIF) {
                continue;
            }
            BigDecimal montantSource = null;
            List<MouvementComptable> lignes = new ArrayList<>();
            for (DefinitionMouvement m : def.getMouvements()) {
                SourceValeur s = sources.findById(m.getIdSourceValeur()).orElseThrow();
                BigDecimal base = montants.get(s.getCode());
                if (base == null) {
                    throw new MoteurException("MONTANT_MANQUANT", "Montant « " + s.getLibelle() + " » (" + s.getCode() + ") manquant");
                }
                if (base.signum() <= 0) {
                    throw new MoteurException("MONTANT_INVALIDE", "Le montant « " + s.getLibelle() + " » doit être supérieur à zéro");
                }
                if (montantSource == null) {
                    montantSource = base; // montant de la source de la première ligne, comme la maquette
                }
                BigDecimal montant = base.multiply(Formule.coefficient(m.getFormule())).setScale(2, RoundingMode.HALF_UP);
                lignes.add(new MouvementComptable(m.getId(), m.getNumeroLigne(), m.getCompteGeneral(), m.getSens(),
                        montant, m.getCodeDevise()));
            }
            EcritureComptable ec = new EcritureComptable("PROV-" + UUID.randomUUID(), v.getId(), def.getId(),
                    texte(d.applicationSource()), texte(d.referenceOperationSource()), d.dateComptable(), d.dateValeur(),
                    texte(d.libelle()) == null ? def.getLibelle() : d.libelle().trim(),
                    montantSource, lignes.getFirst().getCodeDevise(), auteur);
            if (def.getIdJournal() != null) {
                ec.rangerDansJournal(journaux.findById(def.getIdJournal()).orElseThrow().getCode());
            }
            lignes.forEach(ec::ajouter);
            if (!ec.equilibree()) {
                throw new MoteurException("ECRITURE_DESEQUILIBREE",
                        "« " + def.getLibelle() + " » non équilibrée " + ec.ecartsParDevise() + " : génération refusée");
            }
            preparees.add(ec);
        }
        if (preparees.isEmpty()) {
            throw new MoteurException("AUCUNE_DEFINITION", "La version " + v.getNumeroVersion() + " n'a aucune écriture active");
        }
        List<EcritureDto> resultat = new ArrayList<>();
        for (EcritureComptable ec : preparees) {
            ecritures.saveAndFlush(ec);
            ec.attribuerReference("EC-%d-%05d".formatted(ec.getDateComptable().getYear(), ec.getId()));
            resultat.add(dto(ec));
        }
        return resultat;
    }

    public EcritureDto valider(Long id, String utilisateur) {
        EcritureComptable ec = trouver(id);
        ec.valider(utilisateur(utilisateur));
        return dto(ec);
    }

    public EcritureDto annuler(Long id, String utilisateur) {
        utilisateur(utilisateur);
        EcritureComptable ec = trouver(id);
        ec.annuler();
        return dto(ec);
    }

    @Transactional(readOnly = true)
    public List<EcritureDto> lister() {
        return ecritures.findAllByOrderByIdDesc().stream().map(this::dto).toList();
    }

    @Transactional(readOnly = true)
    public EcritureDto detail(Long id) {
        return dto(trouver(id));
    }

    private EcritureDto dto(EcritureComptable ec) {
        EvenementVersion v = versions.findById(ec.getIdEvenementVersion()).orElse(null);
        Evenement e = v == null ? null : evenements.findById(v.getIdEvenement()).orElse(null);
        String libDef = v == null ? null : v.getDefinitions().stream()
                .filter(x -> x.getId().equals(ec.getIdDefinitionEcriture()))
                .map(DefinitionEcriture::getLibelle).findFirst().orElse(null);
        BigDecimal debit = ec.getMouvements().stream().map(MouvementComptable::getMontantDebit).reduce(BigDecimal.ZERO, BigDecimal::add);
        BigDecimal credit = ec.getMouvements().stream().map(MouvementComptable::getMontantCredit).reduce(BigDecimal.ZERO, BigDecimal::add);
        return new EcritureDto(ec.getId(), ec.getReference(), ec.getCodeJournal(), e == null ? null : e.getCode(), e == null ? null : e.getLibelle(),
                ec.getIdEvenementVersion(), v == null ? 0 : v.getNumeroVersion(), ec.getIdDefinitionEcriture(), libDef,
                ec.getApplicationSource(), ec.getReferenceOperationSource(), ec.getDateComptable(), ec.getDateValeur(),
                ec.getLibelle(), ec.getMontantSource(), ec.getCodeDevise(), ec.getStatut().name(),
                ec.getCreePar(), ec.getDateCreation(), ec.getValidePar(), ec.getDateValidation(),
                debit, credit, ec.ecartsParDevise(), ec.equilibree(),
                ec.getMouvements().stream().map(m -> new EcritureDto.MouvementDto(m.getNumeroLigne(), m.getCompteGeneral(),
                        m.getSens().name(), m.getSens() == Sens.D ? m.getMontantDebit() : null,
                        m.getSens() == Sens.C ? m.getMontantCredit() : null, m.getCodeDevise())).toList());
    }

    private EcritureComptable trouver(Long id) {
        return ecritures.findById(id).orElseThrow(() -> new MoteurException("ECRITURE_INCONNUE", "Écriture " + id + " introuvable"));
    }

    private static String utilisateur(String u) {
        if (u == null || u.isBlank()) {
            throw new MoteurException("UTILISATEUR_REQUIS", "Indiquez qui fait l'action");
        }
        return u.trim();
    }

    private static String texte(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }
}
