package com.dmplus.moteurcomptable.parametrage.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;

/** Un journal comptable (JPL placements, JRV revenus, JIN inventaire, SIT situation…). Lié aux rubriques. */
@Entity
@Table(name = "mc_journal")
public class Journal {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_journal")
    private Long id;
    @Column(nullable = false, unique = true, length = 20)
    private String code;
    @Column(nullable = false, length = 160)
    private String libelle;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutReferentiel statut = StatutReferentiel.ACTIF;
    @Column(name = "date_creation", nullable = false)
    private OffsetDateTime dateCreation = OffsetDateTime.now();

    protected Journal() {
    }

    public Journal(String code, String libelle) {
        this.code = code;
        this.libelle = libelle;
    }

    public void changerStatut(StatutReferentiel s) { this.statut = s; }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public StatutReferentiel getStatut() { return statut; }
    public OffsetDateTime getDateCreation() { return dateCreation; }
}
