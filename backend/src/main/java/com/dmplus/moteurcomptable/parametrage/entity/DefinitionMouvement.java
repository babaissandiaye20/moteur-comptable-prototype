package com.dmplus.moteurcomptable.parametrage.entity;

import com.dmplus.moteurcomptable.shared.entity.Sens;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

/** Une ligne de la définition : compte général, sens, source du montant, formule et devise. */
@Entity
@Table(name = "mc_definition_mouvement")
public class DefinitionMouvement {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_definition_mouvement")
    private Long id;
    @Column(name = "numero_ligne", nullable = false)
    private int numeroLigne;
    @Column(name = "compte_general", nullable = false, length = 40)
    private String compteGeneral;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 1)
    private Sens sens;
    @Column(name = "id_source_valeur", nullable = false)
    private Long idSourceValeur;
    @Column(nullable = false, length = 400)
    private String formule = "MONTANT";
    @Column(name = "code_devise", nullable = false, length = 5)
    private String codeDevise;

    protected DefinitionMouvement() {
    }

    public DefinitionMouvement(int numeroLigne, String compteGeneral, Sens sens, Long idSourceValeur,
                               String formule, String codeDevise) {
        this.numeroLigne = numeroLigne;
        this.compteGeneral = compteGeneral;
        this.sens = sens;
        this.idSourceValeur = idSourceValeur;
        this.formule = formule;
        this.codeDevise = codeDevise;
    }

    public Long getId() { return id; }
    public int getNumeroLigne() { return numeroLigne; }
    public String getCompteGeneral() { return compteGeneral; }
    public Sens getSens() { return sens; }
    public Long getIdSourceValeur() { return idSourceValeur; }
    public String getFormule() { return formule; }
    public String getCodeDevise() { return codeDevise; }
}
