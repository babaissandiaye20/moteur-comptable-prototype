package com.dmplus.moteurcomptable.parametrage.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

/** Ce qui se passe précisément (DEC_TIR : décaissement d'un tirage). Appartient à une seule rubrique, du dernier niveau. */
@Entity
@Table(name = "mc_evenement", indexes = @Index(name = "idx_mc_evenement_rubrique", columnList = "id_rubrique"))
public class Evenement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_evenement")
    private Long id;
    @Column(name = "id_rubrique", nullable = false)
    private Long idRubrique;
    @Column(nullable = false, unique = true, length = 60)
    private String code;
    @Column(nullable = false, length = 200)
    private String libelle;
    @Column(columnDefinition = "text")
    private String description;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutReferentiel statut = StatutReferentiel.ACTIF;
    @Column(name = "date_creation", nullable = false)
    private OffsetDateTime dateCreation = OffsetDateTime.now();

    protected Evenement() {
    }

    public Evenement(Long idRubrique, String code, String libelle, String description) {
        this.idRubrique = idRubrique;
        this.code = code;
        this.libelle = libelle;
        this.description = description;
    }

    public void changerStatut(StatutReferentiel s) { this.statut = s; }

    /** L'événement descend dans une sous-rubrique quand sa rubrique cesse d'être un dernier niveau. */
    public void rattacherA(Long idRubrique) { this.idRubrique = idRubrique; }

    public Long getId() { return id; }
    public Long getIdRubrique() { return idRubrique; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public String getDescription() { return description; }
    public StatutReferentiel getStatut() { return statut; }
    public OffsetDateTime getDateCreation() { return dateCreation; }
}
