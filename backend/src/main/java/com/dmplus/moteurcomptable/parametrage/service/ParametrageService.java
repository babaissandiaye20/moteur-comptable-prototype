package com.dmplus.moteurcomptable.parametrage.service;

import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.DefinitionSaisie;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.MouvementSaisi;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.VersionDto;
import com.dmplus.moteurcomptable.parametrage.entity.Compte;
import com.dmplus.moteurcomptable.parametrage.entity.DefinitionEcriture;
import com.dmplus.moteurcomptable.parametrage.entity.DefinitionMouvement;
import com.dmplus.moteurcomptable.parametrage.entity.Evenement;
import com.dmplus.moteurcomptable.parametrage.entity.EvenementVersion;
import com.dmplus.moteurcomptable.parametrage.entity.HistoriqueValidation;
import com.dmplus.moteurcomptable.parametrage.entity.Journal;
import com.dmplus.moteurcomptable.parametrage.entity.Rubrique;
import com.dmplus.moteurcomptable.parametrage.entity.SourceValeur;
import com.dmplus.moteurcomptable.parametrage.entity.StatutReferentiel;
import com.dmplus.moteurcomptable.parametrage.entity.StatutVersion;
import com.dmplus.moteurcomptable.parametrage.repository.CompteRepository;
import com.dmplus.moteurcomptable.parametrage.repository.EvenementRepository;
import com.dmplus.moteurcomptable.parametrage.repository.EvenementVersionRepository;
import com.dmplus.moteurcomptable.parametrage.repository.HistoriqueValidationRepository;
import com.dmplus.moteurcomptable.parametrage.repository.JournalRepository;
import com.dmplus.moteurcomptable.parametrage.repository.RubriqueRepository;
import com.dmplus.moteurcomptable.parametrage.repository.SourceValeurRepository;
import com.dmplus.moteurcomptable.shared.entity.Sens;
import com.dmplus.moteurcomptable.shared.exception.MoteurException;
import com.dmplus.moteurcomptable.shared.service.Formule;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Le paramétrage du modèle du lead : rubrique (récursive) → événement → version datée → définitions d'écriture → mouvements.
 * Les contrôles listés en fin de son script SQL sont faits ici, dans une transaction.
 */
@Service
@Transactional
public class ParametrageService {

    private static final Pattern CODE = Pattern.compile("^[A-Z0-9_]+$");
    private static final Pattern COMPTE = Pattern.compile("^[A-Z0-9_]{1,40}$");
    private static final Pattern DEVISE = Pattern.compile("^[A-Z]{2,5}$");

    private final RubriqueRepository rubriques;
    private final EvenementRepository evenements;
    private final SourceValeurRepository sources;
    private final EvenementVersionRepository versions;
    private final HistoriqueValidationRepository historique;
    private final CompteRepository comptes;
    private final JournalRepository journaux;

    public ParametrageService(RubriqueRepository rubriques, EvenementRepository evenements,
                              SourceValeurRepository sources, EvenementVersionRepository versions,
                              HistoriqueValidationRepository historique, CompteRepository comptes,
                              JournalRepository journaux) {
        this.rubriques = rubriques;
        this.evenements = evenements;
        this.sources = sources;
        this.versions = versions;
        this.historique = historique;
        this.comptes = comptes;
        this.journaux = journaux;
    }

    // ---------- Référentiels ----------

    public Rubrique creerRubrique(String code, String libelle, String description) {
        return creerRubrique(null, code, libelle, description, null, null);
    }

    /**
     * Une rubrique de premier niveau (idParent vide) ou une sous-rubrique, sans limite de profondeur.
     * Les événements restent au dernier niveau : si le parent en porte, ils descendent dans la nouvelle sous-rubrique.
     */
    public Rubrique creerRubrique(Long idParent, String code, String libelle, String description, List<Long> idJournaux) {
        return creerRubrique(idParent, code, libelle, description, idJournaux, null);
    }

    public Rubrique creerRubrique(Long idParent, String code, String libelle, String description, List<Long> idJournaux,
                                  List<Long> idComptes) {
        if (idParent != null) {
            Rubrique parent = rubrique(idParent);
            if (parent.getStatut() != StatutReferentiel.ACTIF) {
                throw new MoteurException("RUBRIQUE_INACTIVE", "La rubrique " + parent.getCode() + " est inactive");
            }
        }
        String c = code(code, 40);
        if (rubriques.existsByCode(c)) {
            throw new MoteurException("DEJA_EXISTANT", "La rubrique " + c + " existe déjà");
        }
        Rubrique r = new Rubrique(idParent, c, libelle(libelle), texte(description));
        r.remplacerJournaux(journauxActifs(idJournaux));
        r.remplacerComptes(comptesActifs(idComptes));
        r = rubriques.save(r);
        if (idParent != null) {
            // Les journaux du parent restent valables pour ces événements : la sous-rubrique en hérite.
            for (Evenement e : evenements.findByIdRubrique(idParent)) {
                e.rattacherA(r.getId());
            }
        }
        return r;
    }

    /** Les journaux où la rubrique apparaît (un journal peut servir à plusieurs rubriques). */
    public Rubrique journauxRubrique(Long id, List<Long> idJournaux) {
        Rubrique r = rubrique(id);
        r.remplacerJournaux(journauxActifs(idJournaux));
        return r;
    }

    /**
     * Les comptes de la rubrique. Ses sous-rubriques en héritent ; une ligne de version ne peut prendre que les comptes
     * de la rubrique de l'événement et de ses parents (tous les comptes si aucun n'est rattaché dans la chaîne).
     */
    public Rubrique comptesRubrique(Long id, List<Long> idComptes) {
        Rubrique r = rubrique(id);
        r.remplacerComptes(comptesActifs(idComptes));
        return r;
    }

    /** Un événement se rattache à une rubrique du dernier niveau : c'est elle qui sert au paramétrage. */
    public Evenement creerEvenement(Long idRubrique, String code, String libelle, String description) {
        Rubrique r = rubrique(idRubrique);
        if (r.getStatut() != StatutReferentiel.ACTIF) {
            throw new MoteurException("RUBRIQUE_INACTIVE", "La rubrique " + r.getCode() + " est inactive");
        }
        if (rubriques.existsByIdParent(r.getId())) {
            throw new MoteurException("RUBRIQUE_NON_FINALE", "La rubrique " + r.getCode()
                    + " a des sous-rubriques : rattachez l'événement à une rubrique du dernier niveau");
        }
        String c = code(code, 60);
        if (evenements.existsByCode(c)) {
            throw new MoteurException("DEJA_EXISTANT", "L'événement " + c + " existe déjà");
        }
        return evenements.save(new Evenement(r.getId(), c, libelle(libelle), texte(description)));
    }

    /** Un compte du référentiel. Le paramétrage choisit librement ses comptes parmi les comptes actifs. */
    public Compte creerCompte(String numero, String libelle) {
        String n = numero == null ? "" : numero.trim().toUpperCase();
        if (!COMPTE.matcher(n).matches()) {
            throw new MoteurException("COMPTE_INVALIDE", "Numéro de compte « " + numero + " » invalide : chiffres, lettres et _, 40 caractères au plus");
        }
        if (comptes.existsByNumero(n)) {
            throw new MoteurException("DEJA_EXISTANT", "Le compte " + n + " existe déjà");
        }
        return comptes.save(new Compte(n, libelle(libelle)));
    }

    public Journal creerJournal(String code, String libelle) {
        String c = code(code, 20);
        if (journaux.existsByCode(c)) {
            throw new MoteurException("DEJA_EXISTANT", "Le journal " + c + " existe déjà");
        }
        return journaux.save(new Journal(c, libelle(libelle)));
    }

    /** Une source du catalogue global. Le code est ce que l'application source envoie (TIRAGE, INTERETS…). */
    public SourceValeur creerSource(String code, String libelle, String description) {
        String c = code(code, 80);
        if (sources.existsByCode(c)) {
            throw new MoteurException("DEJA_EXISTANT", "La source " + c + " existe déjà dans le catalogue");
        }
        return sources.save(new SourceValeur(c, libelle(libelle), texte(description)));
    }

    public Rubrique statutRubrique(Long id, StatutReferentiel s) {
        Rubrique r = rubrique(id);
        r.changerStatut(statut(s));
        return r;
    }

    public Compte statutCompte(Long id, StatutReferentiel s) {
        Compte c = comptes.findById(id).orElseThrow(() -> new MoteurException("COMPTE_INCONNU", "Compte " + id + " introuvable"));
        c.changerStatut(statut(s));
        return c;
    }

    public Journal statutJournal(Long id, StatutReferentiel s) {
        Journal j = journaux.findById(id).orElseThrow(() -> new MoteurException("JOURNAL_INCONNU", "Journal " + id + " introuvable"));
        j.changerStatut(statut(s));
        return j;
    }

    public Evenement statutEvenement(Long id, StatutReferentiel s) {
        Evenement e = evenement(id);
        e.changerStatut(statut(s));
        return e;
    }

    public SourceValeur statutSource(Long id, StatutReferentiel s) {
        SourceValeur v = sources.findById(id).orElseThrow(() -> new MoteurException("SOURCE_INCONNUE", "Source " + id + " introuvable"));
        v.changerStatut(statut(s));
        return v;
    }

    // ---------- Versions ----------

    /** Crée la version suivante de l'événement, au statut BROUILLON. */
    public EvenementVersion creerVersion(VersionDto d) {
        Evenement e = evenement(d.idEvenement());
        String auteur = utilisateur(d.utilisateur());
        EvenementVersion v = new EvenementVersion(e.getId(), versions.dernierNumero(e.getId()) + 1,
                d.dateDebutValidite(), d.dateFinValidite(), texte(d.commentaire()), auteur);
        remplir(v, e, d.definitions());
        v = versions.save(v);
        historique.save(new HistoriqueValidation(v.getId(), "Création du brouillon", null, StatutVersion.BROUILLON,
                texte(d.commentaire()), auteur));
        return v;
    }

    /** Un brouillon se corrige librement ; une version transmise ou plus loin ne se modifie plus. */
    public EvenementVersion modifierBrouillon(Long id, VersionDto d) {
        EvenementVersion v = version(id);
        exigerBrouillon(v);
        Evenement e = evenement(v.getIdEvenement());
        String auteur = utilisateur(d.utilisateur());
        v.modifier(d.dateDebutValidite(), d.dateFinValidite(), texte(d.commentaire()));
        v.viderDefinitions();
        versions.flush(); // les anciennes lignes partent avant l'arrivée des nouvelles (codes uniques)
        remplir(v, e, d.definitions());
        historique.save(new HistoriqueValidation(v.getId(), "Brouillon modifié", StatutVersion.BROUILLON, StatutVersion.BROUILLON,
                texte(d.commentaire()), auteur));
        return v;
    }

    public void supprimerBrouillon(Long id) {
        EvenementVersion v = version(id);
        exigerBrouillon(v);
        historique.deleteByIdEvenementVersion(v.getId());
        versions.delete(v);
    }

    /** Fait avancer la version dans le circuit et enregistre l'étape dans l'historique. */
    public EvenementVersion transition(Long id, String action, String commentaire, String utilisateur) {
        return transition(id, action, commentaire, utilisateur, false);
    }

    /**
     * Avec cloturerPrecedente, l'activation clôt la version active qui commence avant celle-ci : elle reste active
     * jusqu'à la veille. Sinon, un chevauchement de période est refusé.
     */
    public EvenementVersion transition(Long id, String action, String commentaire, String utilisateur, boolean cloturerPrecedente) {
        EvenementVersion v = version(id);
        String qui = utilisateur(utilisateur);
        StatutVersion cible = switch (action == null ? "" : action.trim().toUpperCase()) {
            case "TRANSMETTRE" -> StatutVersion.TRANSMIS;
            case "VERIFIER" -> StatutVersion.VERIFIE;
            case "REJETER" -> StatutVersion.REJETE;
            case "ACTIVER" -> StatutVersion.ACTIF;
            case "EXPIRER" -> StatutVersion.EXPIRE;
            case "DESACTIVER" -> StatutVersion.DESACTIVE;
            case "REMETTRE_EN_BROUILLON" -> StatutVersion.BROUILLON;
            case "REVENIR_TRANSMIS" -> StatutVersion.TRANSMIS;
            case "REVENIR_VERIFIE" -> StatutVersion.VERIFIE;
            default -> throw new MoteurException("ACTION_INCONNUE", "Action « " + action + " » inconnue");
        };
        if (cible == StatutVersion.REJETE && texte(commentaire) == null) {
            throw new MoteurException("COMMENTAIRE_REQUIS", "Indiquez pourquoi la version est rejetée");
        }
        boolean retour = cible.ordinal() < v.getStatut().ordinal() && cible != StatutVersion.REJETE;
        if (retour && v.getStatut() == StatutVersion.ACTIF) {
            long n = versions.nombreEcritures(v.getId());
            if (n > 0) {
                throw new MoteurException("VERSION_UTILISEE", "La version " + v.getNumeroVersion() + " a déjà produit " + n
                        + " écriture(s) : elle ne se modifie plus. Créez une nouvelle version à partir de celle-ci.");
            }
        }
        if (cible == StatutVersion.TRANSMIS || cible == StatutVersion.ACTIF) {
            controlerContenu(v, evenement(v.getIdEvenement()));
        }
        if (cible == StatutVersion.ACTIF) {
            for (EvenementVersion autre : versions.findByIdEvenementAndStatut(v.getIdEvenement(), StatutVersion.ACTIF)) {
                if (autre.getId().equals(v.getId()) || !autre.chevauche(v)) {
                    continue;
                }
                boolean cloturable = autre.getDateDebutValidite().isBefore(v.getDateDebutValidite())
                        && (autre.getDateFinValidite() == null || v.getDateFinValidite() == null
                        || !autre.getDateFinValidite().isAfter(v.getDateFinValidite()));
                if (!cloturerPrecedente || !cloturable) {
                    throw new MoteurException("PERIODE_DEJA_COUVERTE",
                            "La version " + autre.getNumeroVersion() + " est déjà active sur cette période"
                                    + (cloturable ? " : vous pouvez la clore au " + v.getDateDebutValidite().minusDays(1)
                                    + " pour que la version " + v.getNumeroVersion() + " prenne le relais"
                                    : " : elle commence le même jour ou après, désactivez-la ou changez les dates"));
                }
                LocalDate fin = v.getDateDebutValidite().minusDays(1);
                autre.cloturerAu(fin);
                versions.saveAndFlush(autre); // la base doit voir la période close avant l'activation (exclusion GiST)
                historique.save(new HistoriqueValidation(autre.getId(), "Clôture de période", StatutVersion.ACTIF, StatutVersion.ACTIF,
                        "Remplacée par la version " + v.getNumeroVersion() + " à partir du " + v.getDateDebutValidite(), qui));
            }
        }
        StatutVersion avant = v.passerA(cible);
        String libelle = retour && cible != StatutVersion.BROUILLON ? "Retour à l'étape " + (cible == StatutVersion.TRANSMIS ? "Transmis" : "Vérifié")
                : libelleAction(cible);
        historique.save(new HistoriqueValidation(v.getId(), libelle, avant, cible, texte(commentaire), qui));
        return v;
    }

    /**
     * Fixe, change ou retire la date de fin d'une version active. Elle ne peut pas couper des écritures déjà produites,
     * ni faire chevaucher une autre version active.
     */
    public EvenementVersion changerDateFin(Long id, LocalDate fin, String commentaire, String utilisateur) {
        EvenementVersion v = version(id);
        String qui = utilisateur(utilisateur);
        LocalDate derniere = versions.derniereDateComptable(v.getId());
        if (fin != null && derniere != null && fin.isBefore(derniere)) {
            throw new MoteurException("ECRITURES_APRES_FIN", "Une écriture datée du " + derniere
                    + " a déjà été produite avec cette version : la date de fin ne peut pas être antérieure");
        }
        LocalDate avant = v.getDateFinValidite();
        v.changerDateFin(fin);
        for (EvenementVersion autre : versions.findByIdEvenementAndStatut(v.getIdEvenement(), StatutVersion.ACTIF)) {
            if (!autre.getId().equals(v.getId()) && autre.chevauche(v)) {
                throw new MoteurException("PERIODE_DEJA_COUVERTE", "La version " + autre.getNumeroVersion()
                        + " est active à partir du " + autre.getDateDebutValidite() + " : la date de fin doit être avant");
            }
        }
        historique.save(new HistoriqueValidation(v.getId(), "Date de fin modifiée", StatutVersion.ACTIF, StatutVersion.ACTIF,
                (avant == null ? "sans fin" : avant.toString()) + " → " + (fin == null ? "sans fin" : fin.toString())
                        + (texte(commentaire) == null ? "" : " · " + commentaire.trim()), qui));
        return v;
    }

    @Transactional(readOnly = true)
    public List<HistoriqueValidation> historique(Long idVersion) {
        version(idVersion);
        return historique.findByIdEvenementVersionOrderByDateActionAscIdAsc(idVersion);
    }

    @Transactional(readOnly = true)
    public Vue tout() {
        return new Vue(rubriques.findAllByOrderByCodeAsc(), evenements.findAllByOrderByCodeAsc(),
                sources.findAllByOrderByCodeAsc(), versions.findAllByOrderByIdEvenementAscNumeroVersionDesc(),
                comptes.findAllByOrderByNumeroAsc(), journaux.findAllByOrderByCodeAsc());
    }

    public record Vue(List<Rubrique> rubriques, List<Evenement> evenements, List<SourceValeur> sources,
                      List<EvenementVersion> versions, List<Compte> comptes, List<Journal> journaux) {
    }

    // ---------- Contrôles ----------

    private void remplir(EvenementVersion v, Evenement e, List<DefinitionSaisie> definitions) {
        if (definitions == null || definitions.isEmpty()) {
            throw new MoteurException("VERSION_INCOMPLETE", "Ajoutez au moins une écriture à la version");
        }
        int ordre = 1;
        for (DefinitionSaisie ds : definitions) {
            String lib = ds.libelle() == null || ds.libelle().isBlank() ? "Écriture " + ordre : ds.libelle().trim();
            DefinitionEcriture def = new DefinitionEcriture(
                    "EC_" + e.getCode() + "_V" + v.getNumeroVersion() + "_" + ordre,
                    lib, ordre, journalDeLaRubrique(ds.idJournal(), e, lib));
            int ligne = 1;
            for (MouvementSaisi m : ds.mouvements() == null ? List.<MouvementSaisi>of() : ds.mouvements()) {
                String ou = "« " + lib + " », ligne " + ligne;
                String compte = m.compteGeneral() == null ? "" : m.compteGeneral().trim().toUpperCase();
                if (!COMPTE.matcher(compte).matches()) {
                    throw new MoteurException("COMPTE_INVALIDE", ou + " : compte général manquant ou invalide (chiffres, lettres, _)");
                }
                if (m.sens() == null) {
                    throw new MoteurException("SENS_REQUIS", ou + " : indiquez le sens, D ou C");
                }
                String devise = m.codeDevise() == null ? "" : m.codeDevise().trim().toUpperCase();
                if (!DEVISE.matcher(devise).matches()) {
                    throw new MoteurException("DEVISE_INVALIDE", ou + " : devise manquante ou invalide (XOF, EUR…)");
                }
                def.ajouter(new DefinitionMouvement(ligne++, compte, m.sens(), m.idSourceValeur(),
                        Formule.normaliser(m.formule()), devise));
            }
            v.ajouter(def);
            ordre++;
        }
        controlerContenu(v, e);
    }

    /**
     * Chaque écriture : au moins deux mouvements, des sources actives du catalogue, et l'équilibre garanti
     * pour chaque source et chaque devise (somme des coefficients au débit = au crédit).
     */
    private void controlerContenu(EvenementVersion v, Evenement e) {
        if (v.getDefinitions().isEmpty()) {
            throw new MoteurException("VERSION_INCOMPLETE", "La version n'a aucune écriture");
        }
        Set<Long> permis = comptesDeLaChaine(e.getIdRubrique());
        for (DefinitionEcriture d : v.getDefinitions()) {
            if (d.getMouvements().size() < 2) {
                throw new MoteurException("ECRITURE_INCOMPLETE", "« " + d.getLibelle() + " » : il faut au moins deux mouvements");
            }
            Map<String, BigDecimal> ecart = new HashMap<>();
            for (DefinitionMouvement m : d.getMouvements()) {
                Compte compte = comptes.findByNumero(m.getCompteGeneral()).orElseThrow(() -> new MoteurException("COMPTE_INCONNU",
                        "« " + d.getLibelle() + " », ligne " + m.getNumeroLigne() + " : le compte " + m.getCompteGeneral()
                                + " n'existe pas dans le référentiel des comptes"));
                if (compte.getStatut() != StatutReferentiel.ACTIF) {
                    throw new MoteurException("COMPTE_INACTIF", "Le compte " + compte.getNumero() + " est inactif");
                }
                if (!permis.isEmpty() && !permis.contains(compte.getId())) {
                    throw new MoteurException("COMPTE_HORS_RUBRIQUE", "« " + d.getLibelle() + " », ligne " + m.getNumeroLigne()
                            + " : le compte " + compte.getNumero() + " n'est pas rattaché à la rubrique de l'événement " + e.getCode());
                }
                SourceValeur s = sources.findById(m.getIdSourceValeur() == null ? -1 : m.getIdSourceValeur())
                        .orElseThrow(() -> new MoteurException("SOURCE_INCONNUE",
                                "« " + d.getLibelle() + " », ligne " + m.getNumeroLigne() + " : choisissez la source du montant"));
                if (s.getStatut() != StatutReferentiel.ACTIF) {
                    throw new MoteurException("SOURCE_INACTIVE", "La source " + s.getCode() + " est inactive");
                }
                BigDecimal k = Formule.coefficient(m.getFormule());
                ecart.merge(s.getLibelle() + " en " + m.getCodeDevise(), m.getSens() == Sens.D ? k : k.negate(), BigDecimal::add);
            }
            ecart.forEach((cle, reste) -> {
                if (reste.signum() != 0) {
                    throw new MoteurException("ECRITURE_DESEQUILIBREE",
                            "« " + d.getLibelle() + " » déséquilibrée pour « " + cle
                                    + " » : le débit et le crédit doivent prendre la même part de cette source");
                }
            });
        }
    }

    private static String libelleAction(StatutVersion cible) {
        return switch (cible) {
            case TRANSMIS -> "Transmission pour vérification";
            case VERIFIE -> "Vérification";
            case REJETE -> "Rejet";
            case ACTIF -> "Activation";
            case EXPIRE -> "Expiration";
            case DESACTIVE -> "Désactivation";
            case BROUILLON -> "Remise en brouillon pour correction";
        };
    }

    /** Le journal choisi doit être actif et rattaché à la rubrique de l'événement ou à l'une de ses rubriques parentes. */
    private Long journalDeLaRubrique(Long idJournal, Evenement e, String ou) {
        if (idJournal == null) {
            return null;
        }
        Journal j = journaux.findById(idJournal)
                .orElseThrow(() -> new MoteurException("JOURNAL_INCONNU", "« " + ou + " » : journal " + idJournal + " introuvable"));
        if (j.getStatut() != StatutReferentiel.ACTIF) {
            throw new MoteurException("JOURNAL_INACTIF", "Le journal " + j.getCode() + " est inactif");
        }
        Set<Long> vus = new HashSet<>();
        for (Long id = e.getIdRubrique(); id != null && vus.add(id); ) {
            Rubrique r = rubrique(id);
            if (r.getIdJournaux().contains(j.getId())) {
                return j.getId();
            }
            id = r.getIdParent();
        }
        throw new MoteurException("JOURNAL_HORS_RUBRIQUE", "« " + ou + " » : le journal " + j.getCode()
                + " n'est pas rattaché à la rubrique de l'événement " + e.getCode());
    }

    /** Les comptes rattachés à la rubrique et à ses parents ; vide si aucun : tous les comptes sont alors permis. */
    private Set<Long> comptesDeLaChaine(Long idRubrique) {
        Set<Long> res = new HashSet<>(), vus = new HashSet<>();
        for (Long id = idRubrique; id != null && vus.add(id); ) {
            Rubrique r = rubrique(id);
            res.addAll(r.getIdComptes());
            id = r.getIdParent();
        }
        return res;
    }

    private Set<Long> comptesActifs(List<Long> ids) {
        Set<Long> res = new LinkedHashSet<>();
        for (Long id : ids == null ? List.<Long>of() : ids) {
            Compte c = comptes.findById(id == null ? -1 : id)
                    .orElseThrow(() -> new MoteurException("COMPTE_INCONNU", "Compte " + id + " introuvable"));
            if (c.getStatut() != StatutReferentiel.ACTIF) {
                throw new MoteurException("COMPTE_INACTIF", "Le compte " + c.getNumero() + " est inactif");
            }
            res.add(c.getId());
        }
        return res;
    }

    private Set<Long> journauxActifs(List<Long> ids) {
        Set<Long> res = new LinkedHashSet<>();
        for (Long id : ids == null ? List.<Long>of() : ids) {
            Journal j = journaux.findById(id == null ? -1 : id)
                    .orElseThrow(() -> new MoteurException("JOURNAL_INCONNU", "Journal " + id + " introuvable"));
            if (j.getStatut() != StatutReferentiel.ACTIF) {
                throw new MoteurException("JOURNAL_INACTIF", "Le journal " + j.getCode() + " est inactif");
            }
            res.add(j.getId());
        }
        return res;
    }

    private Rubrique rubrique(Long id) {
        return rubriques.findById(id == null ? -1 : id)
                .orElseThrow(() -> new MoteurException("RUBRIQUE_INCONNUE", "Choisissez une rubrique existante"));
    }

    private Evenement evenement(Long id) {
        return evenements.findById(id == null ? -1 : id)
                .orElseThrow(() -> new MoteurException("EVENEMENT_INCONNU", "Choisissez un événement existant"));
    }

    private EvenementVersion version(Long id) {
        return versions.findById(id).orElseThrow(() -> new MoteurException("VERSION_INCONNUE", "Version " + id + " introuvable"));
    }

    private static void exigerBrouillon(EvenementVersion v) {
        if (v.getStatut() != StatutVersion.BROUILLON) {
            throw new MoteurException("VERSION_FIGEE", "La version " + v.getNumeroVersion() + " est " + v.getStatut()
                    + " : elle ne se modifie plus. Créez une nouvelle version.");
        }
    }

    private static String code(String v, int max) {
        String c = v == null ? "" : v.trim().toUpperCase().replace(' ', '_').replace('-', '_');
        if (c.isEmpty()) {
            throw new MoteurException("CHAMP_REQUIS", "Le code est obligatoire");
        }
        if (c.length() > max || !CODE.matcher(c).matches()) {
            throw new MoteurException("CODE_INVALIDE", "Code « " + v + " » invalide : lettres, chiffres et _ uniquement, " + max + " caractères au plus");
        }
        return c;
    }

    private static String libelle(String v) {
        if (v == null || v.isBlank()) {
            throw new MoteurException("CHAMP_REQUIS", "Le libellé est obligatoire");
        }
        return v.trim();
    }

    private static String texte(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private static String utilisateur(String u) {
        if (u == null || u.isBlank()) {
            throw new MoteurException("UTILISATEUR_REQUIS", "Indiquez qui fait l'action");
        }
        return u.trim();
    }

    private static StatutReferentiel statut(StatutReferentiel s) {
        if (s == null) {
            throw new MoteurException("CHAMP_REQUIS", "Indiquez le statut : ACTIF ou INACTIF");
        }
        return s;
    }
}
