package com.dmplus.moteurcomptable.parametrage.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

/**
 * Un montant que l'événement fournit (« Montant du tirage », « Montant des intérêts »).
 * Le catalogue est propre à chaque événement : un mouvement ne peut prendre qu'une source de son événement.
 */
@Entity
@Table(name = "mc_source_valeur", uniqueConstraints = {
        @UniqueConstraint(name = "uq_mc_source_evenement_code", columnNames = {"id_evenement", "code"}),
        @UniqueConstraint(name = "uq_mc_source_id_evenement", columnNames = {"id_source_valeur", "id_evenement"})})
public class SourceValeur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_source_valeur")
    private Long id;
    @Column(name = "id_evenement", nullable = false)
    private Long idEvenement;
    @Column(nullable = false, length = 80)
    private String code;
    @Column(nullable = false, length = 180)
    private String libelle;
    @Column(columnDefinition = "text")
    private String description;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutReferentiel statut = StatutReferentiel.ACTIF;

    protected SourceValeur() {
    }

    public SourceValeur(Long idEvenement, String code, String libelle, String description) {
        this.idEvenement = idEvenement;
        this.code = code;
        this.libelle = libelle;
        this.description = description;
    }

    public void changerStatut(StatutReferentiel s) { this.statut = s; }

    public Long getId() { return id; }
    public Long getIdEvenement() { return idEvenement; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public String getDescription() { return description; }
    public StatutReferentiel getStatut() { return statut; }
}
