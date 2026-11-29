package com.dmplus.moteurcomptable.ecriture.entity;

import com.dmplus.moteurcomptable.shared.entity.Sens;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;

import java.math.BigDecimal;

/** Une ligne d'écriture : le compte est recopié de la définition, le montant va au débit OU au crédit. */
@Entity
@Table(name = "mc_mouvement_comptable",
        indexes = {@Index(name = "idx_mc_mouvement_ecriture", columnList = "id_ecriture_comptable"),
                @Index(name = "idx_mc_mouvement_compte", columnList = "compte_general")})
public class MouvementComptable {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id_mouvement_comptable")
    private Long id;
    @Column(name = "id_definition_mouvement")
    private Long idDefinitionMouvement;
    @Column(name = "numero_ligne", nullable = false)
    private int numeroLigne;
    @Column(name = "compte_general", nullable = false, length = 40)
    private String compteGeneral;
    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 1)
    private Sens sens;
    @Column(name = "montant_debit", nullable = false, precision = 20, scale = 2)
    private BigDecimal montantDebit;
    @Column(name = "montant_credit", nullable = false, precision = 20, scale = 2)
    private BigDecimal montantCredit;
    @Column(name = "code_devise", nullable = false, length = 5)
    private String codeDevise;

    protected MouvementComptable() {
    }

    public MouvementComptable(Long idDefinitionMouvement, int numeroLigne, String compteGeneral, Sens sens,
                              BigDecimal montant, String codeDevise) {
        this.idDefinitionMouvement = idDefinitionMouvement;
        this.numeroLigne = numeroLigne;
        this.compteGeneral = compteGeneral;
        this.sens = sens;
        this.montantDebit = sens == Sens.D ? montant : BigDecimal.ZERO;
        this.montantCredit = sens == Sens.C ? montant : BigDecimal.ZERO;
        this.codeDevise = codeDevise;
    }

    public Long getId() { return id; }
    public Long getIdDefinitionMouvement() { return idDefinitionMouvement; }
    public int getNumeroLigne() { return numeroLigne; }
    public String getCompteGeneral() { return compteGeneral; }
    public Sens getSens() { return sens; }
    public BigDecimal getMontantDebit() { return montantDebit; }
    public BigDecimal getMontantCredit() { return montantCredit; }
    public String getCodeDevise() { return codeDevise; }
}
