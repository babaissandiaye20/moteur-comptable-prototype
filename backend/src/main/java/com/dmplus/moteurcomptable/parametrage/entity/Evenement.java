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

/** Ce qui se passe précisément (DEC_TIR : décaissement d'un tirage). Appartient à un seul type d'événement. */
@Entity
@Table(name = "mc_evenement", indexes = @Index(name = "idx_mc_evenement_type", columnList = "id_type_evenement"))
public class Evenement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_evenement")
    private Long id;
    @Column(name = "id_type_evenement", nullable = false)
    private Long idTypeEvenement;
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

    public Evenement(Long idTypeEvenement, String code, String libelle, String description) {
        this.idTypeEvenement = idTypeEvenement;
        this.code = code;
        this.libelle = libelle;
        this.description = description;
    }

    public void changerStatut(StatutReferentiel s) { this.statut = s; }

    public Long getId() { return id; }
    public Long getIdTypeEvenement() { return idTypeEvenement; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public String getDescription() { return description; }
    public StatutReferentiel getStatut() { return statut; }
    public OffsetDateTime getDateCreation() { return dateCreation; }
}
