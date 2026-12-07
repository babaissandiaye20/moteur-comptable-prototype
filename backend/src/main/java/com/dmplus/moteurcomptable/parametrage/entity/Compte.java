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

/** Le référentiel des comptes. Le paramétrage choisit librement ses comptes ici (pas de mapping figé, décision du lead). */
@Entity
@Table(name = "mc_compte")
public class Compte {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_compte")
    private Long id;
    @Column(nullable = false, unique = true, length = 40)
    private String numero;
    @Column(nullable = false, length = 200)
    private String libelle;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutReferentiel statut = StatutReferentiel.ACTIF;
    @Column(name = "date_creation", nullable = false)
    private OffsetDateTime dateCreation = OffsetDateTime.now();

    protected Compte() {
    }

    public Compte(String numero, String libelle) {
        this.numero = numero;
        this.libelle = libelle;
    }

    public void changerStatut(StatutReferentiel s) { this.statut = s; }

    public Long getId() { return id; }
    public String getNumero() { return numero; }
    public String getLibelle() { return libelle; }
    public StatutReferentiel getStatut() { return statut; }
    public OffsetDateTime getDateCreation() { return dateCreation; }
}
