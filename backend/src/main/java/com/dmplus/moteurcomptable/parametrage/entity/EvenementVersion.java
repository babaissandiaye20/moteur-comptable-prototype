package com.dmplus.moteurcomptable.parametrage.entity;

import com.dmplus.moteurcomptable.shared.exception.MoteurException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Une version datée des règles d'un événement. Elle ne se modifie qu'en brouillon ;
 * ensuite elle suit le circuit de validation. Une seule version active à une date donnée.
 */
@Entity
@Table(name = "mc_evenement_version",
        uniqueConstraints = @UniqueConstraint(name = "uq_mc_version_numero", columnNames = {"id_evenement", "numero_version"}),
        indexes = @Index(name = "idx_mc_version_evenement", columnList = "id_evenement"))
public class EvenementVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_evenement_version")
    private Long id;
    @Column(name = "id_evenement", nullable = false)
    private Long idEvenement;
    @Column(name = "numero_version", nullable = false)
    private int numeroVersion;
    @Column(name = "date_debut_validite", nullable = false)
    private LocalDate dateDebutValidite;
    @Column(name = "date_fin_validite")
    private LocalDate dateFinValidite;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 25)
    private StatutVersion statut = StatutVersion.BROUILLON;
    @Column(columnDefinition = "text")
    private String commentaire;
    @Column(name = "cree_par", length = 100)
    private String creePar;
    @Column(name = "date_creation", nullable = false)
    private OffsetDateTime dateCreation = OffsetDateTime.now();
    @Column(name = "date_modification")
    private OffsetDateTime dateModification;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @JoinColumn(name = "id_evenement_version", nullable = false)
    @OrderBy("ordre")
    private List<DefinitionEcriture> definitions = new ArrayList<>();

    protected EvenementVersion() {
    }

    public EvenementVersion(Long idEvenement, int numeroVersion, LocalDate debut, LocalDate fin,
                            String commentaire, String creePar) {
        this.idEvenement = idEvenement;
        this.numeroVersion = numeroVersion;
        this.creePar = creePar;
        changerDates(debut, fin);
        this.commentaire = commentaire;
    }

    /** Corrige un brouillon : nouvelles dates et nouveau commentaire. Le service vérifie le statut. */
    public void modifier(LocalDate debut, LocalDate fin, String commentaire) {
        changerDates(debut, fin);
        this.commentaire = commentaire;
        this.dateModification = OffsetDateTime.now();
    }

    public void viderDefinitions() { definitions.clear(); }

    private void changerDates(LocalDate debut, LocalDate fin) {
        if (debut == null) {
            throw new MoteurException("CHAMP_REQUIS", "La date de début de validité est obligatoire");
        }
        if (fin != null && fin.isBefore(debut)) {
            throw new MoteurException("DATES_INCOHERENTES", "La date de fin est antérieure à la date de début");
        }
        this.dateDebutValidite = debut;
        this.dateFinValidite = fin;
    }

    public void ajouter(DefinitionEcriture d) { definitions.add(d); }

    /** Change de statut en respectant le circuit. Renvoie l'ancien statut, pour l'historique. */
    public StatutVersion passerA(StatutVersion cible) {
        if (!statut.peutPasserA(cible)) {
            throw new MoteurException("TRANSITION_INTERDITE",
                    "Une version " + statut + " ne peut pas passer à " + cible);
        }
        StatutVersion avant = statut;
        statut = cible;
        dateModification = OffsetDateTime.now();
        if (cible == StatutVersion.EXPIRE && dateFinValidite == null) {
            dateFinValidite = LocalDate.now().isBefore(dateDebutValidite) ? dateDebutValidite : LocalDate.now();
        }
        return avant;
    }

    /**
     * Clôt la période d'une version active : elle reste ACTIVE jusqu'à cette date incluse, puis une autre version prend le relais.
     * Les opérations antérieures gardent ainsi leur règle, sans trou ni chevauchement de période.
     */
    public void cloturerAu(LocalDate fin) {
        if (statut != StatutVersion.ACTIF) {
            throw new MoteurException("TRANSITION_INTERDITE", "Seule une version active peut être close");
        }
        if (fin == null || fin.isBefore(dateDebutValidite)) {
            throw new MoteurException("DATES_INCOHERENTES",
                    "La version " + numeroVersion + " commence le " + dateDebutValidite + " : elle ne peut pas être close avant");
        }
        this.dateFinValidite = fin;
        this.dateModification = OffsetDateTime.now();
    }

    /** Change la date de fin d'une version active (vide = sans limite). Le service vérifie écritures et chevauchements. */
    public void changerDateFin(LocalDate fin) {
        if (statut != StatutVersion.ACTIF) {
            throw new MoteurException("VERSION_FIGEE", "Seule la date de fin d'une version active se modifie ici");
        }
        if (fin != null && fin.isBefore(dateDebutValidite)) {
            throw new MoteurException("DATES_INCOHERENTES", "La date de fin est antérieure à la date de début (" + dateDebutValidite + ")");
        }
        this.dateFinValidite = fin;
        this.dateModification = OffsetDateTime.now();
    }

    /** La version couvre-t-elle cette date ? (dates inclusives, fin vide = sans limite) */
    public boolean couvre(LocalDate d) {
        return !d.isBefore(dateDebutValidite) && (dateFinValidite == null || !d.isAfter(dateFinValidite));
    }

    /** Les périodes de deux versions se chevauchent-elles ? */
    public boolean chevauche(EvenementVersion autre) {
        LocalDate fin = dateFinValidite == null ? LocalDate.MAX : dateFinValidite;
        LocalDate finAutre = autre.dateFinValidite == null ? LocalDate.MAX : autre.dateFinValidite;
        return !dateDebutValidite.isAfter(finAutre) && !autre.dateDebutValidite.isAfter(fin);
    }

    public Long getId() { return id; }
    public Long getIdEvenement() { return idEvenement; }
    public int getNumeroVersion() { return numeroVersion; }
    public LocalDate getDateDebutValidite() { return dateDebutValidite; }
    public LocalDate getDateFinValidite() { return dateFinValidite; }
    public StatutVersion getStatut() { return statut; }
    public String getCommentaire() { return commentaire; }
    public String getCreePar() { return creePar; }
    public OffsetDateTime getDateCreation() { return dateCreation; }
    public OffsetDateTime getDateModification() { return dateModification; }
    public List<DefinitionEcriture> getDefinitions() { return definitions; }
}
