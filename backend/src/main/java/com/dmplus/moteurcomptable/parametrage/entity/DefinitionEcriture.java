package com.dmplus.moteurcomptable.parametrage.entity;

import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToMany;
import jakarta.persistence.OrderBy;
import jakarta.persistence.Table;
import org.hibernate.annotations.Fetch;
import org.hibernate.annotations.FetchMode;

import java.util.ArrayList;
import java.util.List;

/** Une écriture à produire pour la version. Une version peut en avoir plusieurs, chacune équilibrée séparément. */
@Entity
@Table(name = "mc_definition_ecriture")
public class DefinitionEcriture {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_definition_ecriture")
    private Long id;
    @Column(nullable = false, unique = true, length = 90)
    private String code;
    @Column(nullable = false, length = 200)
    private String libelle;
    @Column(nullable = false)
    private int ordre;
    @Column(name = "id_journal")
    private Long idJournal;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private StatutReferentiel statut = StatutReferentiel.ACTIF;

    @OneToMany(cascade = CascadeType.ALL, orphanRemoval = true, fetch = FetchType.EAGER)
    @Fetch(FetchMode.SUBSELECT)
    @JoinColumn(name = "id_definition_ecriture", nullable = false)
    @OrderBy("numeroLigne")
    private List<DefinitionMouvement> mouvements = new ArrayList<>();

    protected DefinitionEcriture() {
    }

    public DefinitionEcriture(String code, String libelle, int ordre, Long idJournal) {
        this.code = code;
        this.libelle = libelle;
        this.ordre = ordre;
        this.idJournal = idJournal;
    }

    public void ajouter(DefinitionMouvement m) { mouvements.add(m); }

    public Long getId() { return id; }
    public String getCode() { return code; }
    public String getLibelle() { return libelle; }
    public int getOrdre() { return ordre; }
    public Long getIdJournal() { return idJournal; }
    public StatutReferentiel getStatut() { return statut; }
    public List<DefinitionMouvement> getMouvements() { return mouvements; }
}
