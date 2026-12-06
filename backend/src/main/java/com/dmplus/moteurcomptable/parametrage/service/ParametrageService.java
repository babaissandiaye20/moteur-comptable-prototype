package com.dmplus.moteurcomptable.parametrage.service;

import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.DefinitionSaisie;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.MouvementSaisi;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.VersionDto;
import com.dmplus.moteurcomptable.parametrage.entity.DefinitionEcriture;
import com.dmplus.moteurcomptable.parametrage.entity.DefinitionMouvement;
import com.dmplus.moteurcomptable.parametrage.entity.Evenement;
import com.dmplus.moteurcomptable.parametrage.entity.EvenementVersion;
import com.dmplus.moteurcomptable.parametrage.entity.HistoriqueValidation;
import com.dmplus.moteurcomptable.parametrage.entity.SourceValeur;
import com.dmplus.moteurcomptable.parametrage.entity.StatutReferentiel;
import com.dmplus.moteurcomptable.parametrage.entity.StatutVersion;
import com.dmplus.moteurcomptable.parametrage.entity.TypeEvenement;
import com.dmplus.moteurcomptable.parametrage.repository.EvenementRepository;
import com.dmplus.moteurcomptable.parametrage.repository.EvenementVersionRepository;
import com.dmplus.moteurcomptable.parametrage.repository.HistoriqueValidationRepository;
import com.dmplus.moteurcomptable.parametrage.repository.SourceValeurRepository;
import com.dmplus.moteurcomptable.parametrage.repository.TypeEvenementRepository;
import com.dmplus.moteurcomptable.shared.entity.Sens;
import com.dmplus.moteurcomptable.shared.exception.MoteurException;
import com.dmplus.moteurcomptable.shared.service.Formule;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/**
 * Le paramétrage du modèle du lead : type d'événement → événement → version datée → définitions d'écriture → mouvements.
 * Les contrôles listés en fin de son script SQL sont faits ici, dans une transaction.
 */
@Service
@Transactional
public class ParametrageService {

    private static final Pattern CODE = Pattern.compile("^[A-Z0-9_]+$");
    private static final Pattern COMPTE = Pattern.compile("^[A-Z0-9_]{1,40}$");
    private static final Pattern DEVISE = Pattern.compile("^[A-Z]{2,5}$");

    private final TypeEvenementRepository types;
    private final EvenementRepository evenements;
    private final SourceValeurRepository sources;
    private final EvenementVersionRepository versions;
    private final HistoriqueValidationRepository historique;

    public ParametrageService(TypeEvenementRepository types, EvenementRepository evenements,
                              SourceValeurRepository sources, EvenementVersionRepository versions,
                              HistoriqueValidationRepository historique) {
        this.types = types;
        this.evenements = evenements;
        this.sources = sources;
        this.versions = versions;
        this.historique = historique;
    }

    // ---------- Référentiels ----------

    public TypeEvenement creerType(String code, String libelle, String description) {
        String c = code(code, 40);
        if (types.existsByCode(c)) {
            throw new MoteurException("DEJA_EXISTANT", "Le type d'événement " + c + " existe déjà");
        }
        return types.save(new TypeEvenement(c, libelle(libelle), texte(description)));
    }

    public Evenement creerEvenement(Long idType, String code, String libelle, String description) {
        TypeEvenement type = types.findById(idType == null ? -1 : idType)
                .orElseThrow(() -> new MoteurException("TYPE_INCONNU", "Choisissez un type d'événement existant"));
        if (type.getStatut() != StatutReferentiel.ACTIF) {
            throw new MoteurException("TYPE_INACTIF", "Le type " + type.getCode() + " est inactif");
        }
        String c = code(code, 60);
        if (evenements.existsByCode(c)) {
            throw new MoteurException("DEJA_EXISTANT", "L'événement " + c + " existe déjà");
        }
        return evenements.save(new Evenement(type.getId(), c, libelle(libelle), texte(description)));
    }

    /** Un montant que l'événement fournit. Le code est ce que l'application source envoie (TIRAGE, INTERETS…). */
    public SourceValeur creerSource(Long idEvenement, String code, String libelle, String description) {
        Evenement e = evenement(idEvenement);
        String c = code(code, 80);
        if (sources.existsByIdEvenementAndCode(e.getId(), c)) {
            throw new MoteurException("DEJA_EXISTANT", "L'événement " + e.getCode() + " a déjà la source " + c);
        }
        return sources.save(new SourceValeur(e.getId(), c, libelle(libelle), texte(description)));
    }

    public TypeEvenement statutType(Long id, StatutReferentiel s) {
        TypeEvenement t = types.findById(id).orElseThrow(() -> new MoteurException("TYPE_INCONNU", "Type " + id + " introuvable"));
        t.changerStatut(statut(s));
        return t;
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
        return new Vue(types.findAllByOrderByCodeAsc(), evenements.findAllByOrderByCodeAsc(),
                sources.findAllByOrderByIdEvenementAscCodeAsc(), versions.findAllByOrderByIdEvenementAscNumeroVersionDesc());
    }

    public record Vue(List<TypeEvenement> types, List<Evenement> evenements, List<SourceValeur> sources,
                      List<EvenementVersion> versions) {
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
                    lib, ordre);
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
     * Chaque écriture : au moins deux mouvements, des sources de cet événement, et l'équilibre garanti
     * pour chaque source et chaque devise (somme des coefficients au débit = au crédit).
     */
    private void controlerContenu(EvenementVersion v, Evenement e) {
        if (v.getDefinitions().isEmpty()) {
            throw new MoteurException("VERSION_INCOMPLETE", "La version n'a aucune écriture");
        }
        for (DefinitionEcriture d : v.getDefinitions()) {
            if (d.getMouvements().size() < 2) {
                throw new MoteurException("ECRITURE_INCOMPLETE", "« " + d.getLibelle() + " » : il faut au moins deux mouvements");
            }
            Map<String, BigDecimal> ecart = new HashMap<>();
            for (DefinitionMouvement m : d.getMouvements()) {
                SourceValeur s = sources.findById(m.getIdSourceValeur() == null ? -1 : m.getIdSourceValeur())
                        .orElseThrow(() -> new MoteurException("SOURCE_INCONNUE",
                                "« " + d.getLibelle() + " », ligne " + m.getNumeroLigne() + " : choisissez la source du montant"));
                if (!s.getIdEvenement().equals(e.getId())) {
                    throw new MoteurException("SOURCE_AUTRE_EVENEMENT",
                            "« " + d.getLibelle() + " », ligne " + m.getNumeroLigne() + " : la source " + s.getCode()
                                    + " appartient à un autre événement");
                }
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
