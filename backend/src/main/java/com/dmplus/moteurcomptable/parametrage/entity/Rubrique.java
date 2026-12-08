package com.dmplus.moteurcomptable.parametrage.entity;

import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.Table;

import java.time.OffsetDateTime;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Une rubrique (ex-« type d'événement », décision du lead du 06/12/2026). Elle peut avoir des sous-rubriques :
 * Valeur d'acquisition → Valeur d'acquisition d'obligations → Obligations d'État. Seul le dernier niveau porte des
 * événements, donc du paramétrage. Une rubrique peut apparaître dans plusieurs journaux et porter plusieurs comptes ;
 * ses sous-rubriques en héritent.
 */
@Entity
@Table(name = "mc_rubrique")
public class Rubrique {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_rubrique")
    private Long id;
    @Column(name = "id_rubrique_parent")
    private Long idParent;
    @Column(nullable = false, unique = true, length = 40)
    private String code;
    @Column(nullable = false, length = 160)
    private String libelle;
    @Column(columnDefinition = "text")
    private String description;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutReferentiel statut = StatutReferentiel.ACTIF;
    @Column(name = "date_creation", nullable = false)
    private OffsetDateTime dateCreation = OffsetDateTime.now();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mc_rubrique_journal", joinColumns = @JoinColumn(name = "id_rubrique"))
    @Column(name = "id_journal", nullable = false)
    private Set<Long> idJournaux = new LinkedHashSet<>();

    @ElementCollection(fetch = FetchType.EAGER)
    @CollectionTable(name = "mc_rubrique_compte", joinColumns = @JoinColumn(name = "id_rubrique"))
    @Column(name = "id_compte", nullable = false)
    private Set<Long> idComptes = new LinkedHashSet<>();

    protected Rubrique() {
    }

    public Rubrique(Long idParent, String code, String libelle, String description) {
        this.idParent = idParent;
        this.code = code;
        this.libelle = libelle;
        this.description = description;
    }

    public void changerStatut(StatutReferentiel s) { this.statut = s; }

    public void remplacerJournaux(Set<Long> ids) {
        idJournaux.clear();
        idJournaux.addAll(ids);
    }

    public void remplacerComptes(Set<Long> ids) {
        idComptes.clear();
        idComptes.addAll(ids);
    }

    public Long getId() { return id; }
    public Long getIdParent() { return idParent; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public String getDescription() { return description; }
    public StatutReferentiel getStatut() { return statut; }
    public OffsetDateTime getDateCreation() { return dateCreation; }
    public Set<Long> getIdJournaux() { return idJournaux; }
    public Set<Long> getIdComptes() { return idComptes; }
}
