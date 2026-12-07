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
 * Un montant nommé (« Montant du tirage », « Montant des intérêts ») dans le catalogue global des sources de valeur.
 * Demande du lead : les sources ne dépendent pas d'un évènement, les versions les utilisent directement.
 * L'application source envoie chaque montant sous ce code.
 */
@Entity
@Table(name = "mc_source_valeur", uniqueConstraints = @UniqueConstraint(name = "uq_mc_source_code", columnNames = "code"))
public class SourceValeur {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_source_valeur")
    private Long id;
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

    public SourceValeur(String code, String libelle, String description) {
        this.code = code;
        this.libelle = libelle;
        this.description = description;
    }

    public void changerStatut(StatutReferentiel s) { this.statut = s; }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public String getDescription() { return description; }
    public StatutReferentiel getStatut() { return statut; }
}
