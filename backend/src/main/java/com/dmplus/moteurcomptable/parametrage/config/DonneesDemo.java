package com.dmplus.moteurcomptable.parametrage.config;

import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.DefinitionSaisie;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.MouvementSaisi;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.VersionDto;
import com.dmplus.moteurcomptable.parametrage.entity.Evenement;
import com.dmplus.moteurcomptable.parametrage.entity.EvenementVersion;
import com.dmplus.moteurcomptable.parametrage.entity.SourceValeur;
import com.dmplus.moteurcomptable.parametrage.entity.Journal;
import com.dmplus.moteurcomptable.parametrage.entity.Rubrique;
import com.dmplus.moteurcomptable.parametrage.repository.RubriqueRepository;
import com.dmplus.moteurcomptable.parametrage.service.ParametrageService;
import com.dmplus.moteurcomptable.shared.entity.Sens;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

/**
 * Données de démonstration reprises de la maquette du lead (FMI, immobilisations, trésorerie, paiements).
 * Chargées seulement si moteur.donnees-demo=true et si la base est vide. Données fictives.
 */
@Component
@ConditionalOnProperty(name = "moteur.donnees-demo", havingValue = "true")
public class DonneesDemo implements ApplicationRunner {

    private static final String DEMO = "demo";
    private final ParametrageService p;
    private final RubriqueRepository rubriques;

    public DonneesDemo(ParametrageService p, RubriqueRepository rubriques) {
        this.p = p;
        this.rubriques = rubriques;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (rubriques.count() > 0) {
            return;
        }
        Journal jpl = p.creerJournal("JPL", "Journal des placements");
        p.creerJournal("JRV", "Journal des revenus");
        p.creerJournal("JIN", "Journal d'inventaire");
        Journal od = p.creerJournal("OD", "Opérations diverses");
        for (String[] c : new String[][]{{"4711000", "Débiteurs divers"}, {"5711000", "Caisse"}, {"1711000", "Emprunts FMI"},
                {"6611000", "Intérêts des emprunts"}, {"2411000", "Matériel"}, {"4011000", "Fournisseurs"},
                {"5721000", "Banque"}, {"2745", "Titres souverains"}, {"2746", "Titres de sociétés commerciales"},
                {"5211", "Banque A, compte principal"}}) {
            p.creerCompte(c[0], c[1]);
        }
        Rubrique fmi = p.creerRubrique(null, "FMI", "Opérations du FMI", null, List.of(od.getId()));
        Rubrique imo = p.creerRubrique(null, "IMO", "Immobilisations", null, List.of(od.getId()));
        Rubrique trs = p.creerRubrique(null, "TRS", "Trésorerie", null, List.of(od.getId()));
        // Exemple du lead, sur trois niveaux : seul le dernier porte des événements.
        Rubrique va = p.creerRubrique(null, "VAL_ACQ", "Valeur d'acquisition", null, List.of(jpl.getId()));
        Rubrique vao = p.creerRubrique(va.getId(), "VAL_ACQ_OBL", "Valeur d'acquisition d'obligations", null, null);
        p.creerRubrique(vao.getId(), "VAL_ACQ_OBL_ETAT", "Obligations d'État", null, null);
        p.creerRubrique(vao.getId(), "VAL_ACQ_OBL_SOC", "Obligations de sociétés commerciales", null, null);

        Evenement dec = p.creerEvenement(fmi.getId(), "DEC_TIR", "Décaissement d'un tirage", null);
        Evenement remb = p.creerEvenement(fmi.getId(), "REMB_PR", "Remboursement du principal", null);
        Evenement inte = p.creerEvenement(fmi.getId(), "INT_TIR", "Intérêts sur les tirages", null);
        Evenement acq = p.creerEvenement(imo.getId(), "ACQ_IMO", "Acquisition d'immobilisation", null);
        Evenement vir = p.creerEvenement(trs.getId(), "VIR_FND", "Virement de fonds", null);

        SourceValeur tirage = p.creerSource("TIRAGE", "Montant du tirage", null);
        p.creerSource("COMMISSIONS", "Montant des commissions", null);
        SourceValeur principal = p.creerSource("PRINCIPAL", "Montant du principal", null);
        SourceValeur interets = p.creerSource("INTERETS", "Montant des intérêts", null);
        SourceValeur prix = p.creerSource("PRIX", "Prix d'acquisition", null);
        SourceValeur virement = p.creerSource("MONTANT", "Montant du virement", null);

        // DEC_TIR : version 1 expirée, version 2 active depuis le 01/10/2026 (comme la maquette).
        EvenementVersion v1 = version(dec, LocalDate.of(2025, 1, 1), LocalDate.of(2026, 9, 30), "Décaissement du tirage", "4711000", "5711000", tirage);
        activer(v1);
        p.transition(v1.getId(), "EXPIRER", "Remplacée par la version 2", "comptable");
        activer(version(dec, LocalDate.of(2026, 10, 1), null, "Décaissement du tirage", "4711000", "5711000", tirage));
        activer(version(remb, LocalDate.of(2026, 10, 1), null, "Remboursement du principal", "1711000", "4711000", principal));
        activer(version(inte, LocalDate.of(2026, 10, 1), null, "Comptabilisation des intérêts", "6611000", "4711000", interets));
        activer(version(acq, LocalDate.of(2026, 10, 1), null, "Acquisition d'un actif", "2411000", "4011000", prix));
        activer(version(vir, LocalDate.of(2026, 10, 1), null, "Virement de fonds", "5711000", "5721000", virement));
    }

    private EvenementVersion version(Evenement e, LocalDate debut, LocalDate fin, String libelle,
                                     String debit, String credit, SourceValeur s) {
        return p.creerVersion(new VersionDto(e.getId(), debut, fin, null, DEMO, List.of(new DefinitionSaisie(libelle, null, List.of(
                new MouvementSaisi(debit, Sens.D, s.getId(), "MONTANT", "XOF"),
                new MouvementSaisi(credit, Sens.C, s.getId(), "MONTANT", "XOF"))))));
    }

    private void activer(EvenementVersion v) {
        p.transition(v.getId(), "TRANSMETTRE", null, DEMO);
        p.transition(v.getId(), "VERIFIER", null, "comptable");
        p.transition(v.getId(), "ACTIVER", null, "comptable");
    }
}
