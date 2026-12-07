package com.dmplus.moteurcomptable.ecriture.entity;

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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** L'en-tête d'une écriture générée. Elle garde la version et la définition utilisées. */
@Entity
@Table(name = "mc_ecriture_comptable", indexes = {
        @Index(name = "idx_mc_ecriture_date", columnList = "date_comptable"),
        @Index(name = "idx_mc_ecriture_version", columnList = "id_evenement_version"),
        @Index(name = "idx_mc_ecriture_source", columnList = "application_source, reference_operation_source")})
public class EcritureComptable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_ecriture_comptable")
    private Long id;
    @Column(nullable = false, unique = true, length = 70)
    private String reference;
    @Column(name = "id_evenement_version", nullable = false)
    private Long idEvenementVersion;
    @Column(name = "id_definition_ecriture", nullable = false)
    private Long idDefinitionEcriture;
    @Column(name = "code_journal", length = 20)
    private String codeJournal;
    @Column(name = "reference_operation_source", length = 120)
    private String referenceOperationSource;
    @Column(name = "application_source", length = 80)
    private String applicationSource;
    @Column(name = "date_comptable", nullable = false)
    private LocalDate dateComptable;
    @Column(name = "date_valeur")
    private LocalDate dateValeur;
    @Column(nullable = false)
    private String libelle;
    @Column(name = "montant_source", nullable = false, precision = 20, scale = 2)
    private BigDecimal montantSource;
    @Column(name = "code_devise", nullable = false, length = 5)
    private String codeDevise;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutEcriture statut = StatutEcriture.BROUILLON;
    @Column(name = "cree_par", length = 100)
    private String creePar;
    @Column(name = "date_creation", nullable = false)
    private OffsetDateTime dateCreation = OffsetDateTime.now();
    @Column(name = "date_validation")
    private OffsetDateTime dateValidation;
    @Column(name = "valide_par", length = 100)
    private String validePar;

    @OneToMany(cascade = CascadeType.ALL, fetch = FetchType.EAGER)
    @JoinColumn(name = "id_ecriture_comptable", nullable = false)
    @OrderBy("numeroLigne")
    private List<MouvementComptable> mouvements = new ArrayList<>();

    protected EcritureComptable() {
    }

    public EcritureComptable(String referenceProvisoire, Long idEvenementVersion, Long idDefinitionEcriture,
                             String applicationSource, String referenceOperationSource, LocalDate dateComptable,
                             LocalDate dateValeur, String libelle, BigDecimal montantSource, String codeDevise,
                             String creePar) {
        this.reference = referenceProvisoire;
        this.idEvenementVersion = idEvenementVersion;
        this.idDefinitionEcriture = idDefinitionEcriture;
        this.applicationSource = applicationSource;
        this.referenceOperationSource = referenceOperationSource;
        this.dateComptable = dateComptable;
        this.dateValeur = dateValeur;
        this.libelle = libelle;
        this.montantSource = montantSource;
        this.codeDevise = codeDevise;
        this.creePar = creePar;
    }

    public void ajouter(MouvementComptable m) { mouvements.add(m); }

    /** Le code du journal est recopié à la génération, comme les comptes. */
    public void rangerDansJournal(String code) { this.codeJournal = code; }

    public String getCodeJournal() { return codeJournal; }

    /** La référence définitive (EC-2026-00001) est posée dès que l'identifiant est connu. */
    public void attribuerReference(String ref) { this.reference = ref; }

    /** Écart débit − crédit pour chaque devise : tout doit être à zéro. */
    public Map<String, BigDecimal> ecartsParDevise() {
        Map<String, BigDecimal> ecarts = new TreeMap<>();
        mouvements.forEach(m -> ecarts.merge(m.getCodeDevise(), m.getMontantDebit().subtract(m.getMontantCredit()), BigDecimal::add));
        return ecarts;
    }

    public boolean equilibree() {
        return mouvements.size() >= 2 && ecartsParDevise().values().stream().allMatch(e -> e.signum() == 0);
    }

    public void valider(String utilisateur) {
        exigerBrouillon("validée");
        if (!equilibree()) {
            throw new MoteurException("ECRITURE_DESEQUILIBREE", "L'écriture " + reference + " n'est pas équilibrée");
        }
        this.statut = StatutEcriture.VALIDEE;
        this.validePar = utilisateur;
        this.dateValidation = OffsetDateTime.now();
    }

    public void annuler() {
        exigerBrouillon("annulée");
        this.statut = StatutEcriture.ANNULEE;
    }

    private void exigerBrouillon(String quoi) {
        if (statut != StatutEcriture.BROUILLON) {
            throw new MoteurException("STATUT_INVALIDE", "Une écriture " + statut + " ne peut pas être " + quoi);
        }
    }

    public Long getId() { return id; }
    public String getReference() { return reference; }
    public Long getIdEvenementVersion() { return idEvenementVersion; }
    public Long getIdDefinitionEcriture() { return idDefinitionEcriture; }
    public String getReferenceOperationSource() { return referenceOperationSource; }
    public String getApplicationSource() { return applicationSource; }
    public LocalDate getDateComptable() { return dateComptable; }
    public LocalDate getDateValeur() { return dateValeur; }
    public String getLibelle() { return libelle; }
    public BigDecimal getMontantSource() { return montantSource; }
    public String getCodeDevise() { return codeDevise; }
    public StatutEcriture getStatut() { return statut; }
    public String getCreePar() { return creePar; }
    public OffsetDateTime getDateCreation() { return dateCreation; }
    public OffsetDateTime getDateValidation() { return dateValidation; }
    public String getValidePar() { return validePar; }
    public List<MouvementComptable> getMouvements() { return mouvements; }
}
