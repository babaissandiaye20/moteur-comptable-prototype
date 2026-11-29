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

/** Une étape du circuit d'une version : qui, quand, de quel statut à quel statut, avec quel commentaire. */
@Entity
@Table(name = "mc_historique_validation",
        indexes = @Index(name = "idx_mc_historique_version", columnList = "id_evenement_version, date_action DESC"))
public class HistoriqueValidation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_historique")
    private Long id;
    @Column(name = "id_evenement_version", nullable = false)
    private Long idEvenementVersion;
    @Column(nullable = false, length = 60)
    private String action;
    @Enumerated(EnumType.STRING)
    @Column(name = "statut_avant", length = 25)
    private StatutVersion statutAvant;
    @Enumerated(EnumType.STRING)
    @Column(name = "statut_apres", length = 25)
    private StatutVersion statutApres;
    @Column(columnDefinition = "text")
    private String commentaire;
    @Column(name = "effectue_par", nullable = false, length = 100)
    private String effectuePar;
    @Column(name = "date_action", nullable = false)
    private OffsetDateTime dateAction = OffsetDateTime.now();

    protected HistoriqueValidation() {
    }

    public HistoriqueValidation(Long idEvenementVersion, String action, StatutVersion avant, StatutVersion apres,
                                String commentaire, String effectuePar) {
        this.idEvenementVersion = idEvenementVersion;
        this.action = action;
        this.statutAvant = avant;
        this.statutApres = apres;
        this.commentaire = commentaire;
        this.effectuePar = effectuePar;
    }

    public Long getId() { return id; }
    public Long getIdEvenementVersion() { return idEvenementVersion; }
    public String getAction() { return action; }
    public StatutVersion getStatutAvant() { return statutAvant; }
    public StatutVersion getStatutApres() { return statutApres; }
    public String getCommentaire() { return commentaire; }
    public String getEffectuePar() { return effectuePar; }
    public OffsetDateTime getDateAction() { return dateAction; }
}
