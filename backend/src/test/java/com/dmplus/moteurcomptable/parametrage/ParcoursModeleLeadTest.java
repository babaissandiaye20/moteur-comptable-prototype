package com.dmplus.moteurcomptable.parametrage;

import com.dmplus.moteurcomptable.ecriture.dto.DemandeGenerationDto;
import com.dmplus.moteurcomptable.ecriture.dto.EcritureDto;
import com.dmplus.moteurcomptable.ecriture.service.EcritureService;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.DefinitionSaisie;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.MouvementSaisi;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.VersionDto;
import com.dmplus.moteurcomptable.parametrage.entity.Evenement;
import com.dmplus.moteurcomptable.parametrage.entity.EvenementVersion;
import com.dmplus.moteurcomptable.parametrage.entity.SourceValeur;
import com.dmplus.moteurcomptable.parametrage.entity.StatutVersion;
import com.dmplus.moteurcomptable.parametrage.entity.Journal;
import com.dmplus.moteurcomptable.parametrage.entity.Rubrique;
import com.dmplus.moteurcomptable.parametrage.service.ParametrageService;
import com.dmplus.moteurcomptable.shared.entity.Sens;
import com.dmplus.moteurcomptable.shared.exception.MoteurException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import com.dmplus.moteurcomptable.PostgresDeTest;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Le parcours du modèle du lead, de bout en bout, sur PostgreSQL avec le script du lead. */
@SpringBootTest
@Import(PostgresDeTest.class)
@Transactional
class ParcoursModeleLeadTest {

    private static final LocalDate DEBUT = LocalDate.of(2026, 10, 1);

    @Autowired
    ParametrageService p;
    @Autowired
    EcritureService ecritures;

    Evenement dec;
    SourceValeur tirage;
    SourceValeur commissions;

    @BeforeEach
    void parametrer() {
        for (String c : List.of("4711000", "5711000", "5721000", "6311000", "4011000", "4012000")) {
            p.creerCompte(c, "Compte " + c);
        }
        Rubrique fmi = p.creerRubrique("FMI_T", "Opérations du FMI", null);
        dec = p.creerEvenement(fmi.getId(), "DEC_TIR_T", "Décaissement d'un tirage", null);
        tirage = p.creerSource("TIRAGE", "Montant du tirage", null);
        commissions = p.creerSource("COMMISSIONS", "Montant des commissions", null);
    }

    @Test
    void rubriques_sans_limite_de_profondeur_evenements_au_dernier_niveau() {
        Rubrique va = p.creerRubrique("VAL_ACQ", "Valeur d'acquisition", null);
        Rubrique vao = p.creerRubrique(va.getId(), "VAL_ACQ_OBL", "Valeur d'acquisition d'obligations", null, null);
        Rubrique etat = p.creerRubrique(vao.getId(), "VAL_ACQ_OBL_ETAT", "Obligations d'État", null, null);
        assertThat(etat.getIdParent()).isEqualTo(vao.getId());

        assertThatThrownBy(() -> p.creerEvenement(vao.getId(), "ACQ_X", "Acquisition", null))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "RUBRIQUE_NON_FINALE");
        Evenement acq = p.creerEvenement(etat.getId(), "ACQ_OBL_ETAT", "Acquisition d'obligations d'État", null);

        // Pas de limite de profondeur : l'événement descend dans la nouvelle sous-rubrique, qui devient le dernier niveau.
        Rubrique court = p.creerRubrique(etat.getId(), "VAL_ACQ_OBL_ETAT_CT", "Obligations d'État à court terme", null, null);
        assertThat(p.tout().evenements()).filteredOn(e -> e.getId().equals(acq.getId()))
                .extracting(Evenement::getIdRubrique).containsExactly(court.getId());
        Rubrique n5 = p.creerRubrique(court.getId(), "NIVEAU_5", "Cinquième niveau", null, null);
        assertThat(n5.getIdParent()).isEqualTo(court.getId());
    }

    @Test
    void compte_hors_referentiel_ou_inactif_refuse() {
        assertThatThrownBy(() -> brouillon(DEBUT, null, List.of(ecriture("E", "9999999", "5711000", tirage, "MONTANT"))))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "COMPTE_INCONNU");
        Long id = p.tout().comptes().stream().filter(c -> c.getNumero().equals("5711000")).findFirst().orElseThrow().getId();
        p.statutCompte(id, com.dmplus.moteurcomptable.parametrage.entity.StatutReferentiel.INACTIF);
        assertThatThrownBy(() -> brouillon(DEBUT, null, List.of(ecriture("E", "4711000", "5711000", tirage, "MONTANT"))))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "COMPTE_INACTIF");
        assertThatThrownBy(() -> p.creerCompte("4711000", "Doublon"))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "DEJA_EXISTANT");
    }

    @Test
    void journal_de_la_rubrique_parente_recopie_dans_l_ecriture() {
        Journal jpl = p.creerJournal("JPL", "Journal des placements");
        Journal jrv = p.creerJournal("JRV", "Journal des revenus");
        Rubrique va = p.creerRubrique(null, "VAL_ACQ", "Valeur d'acquisition", null, List.of(jpl.getId()));
        Rubrique etat = p.creerRubrique(va.getId(), "VAL_ACQ_ETAT", "Obligations d'État", null, null);
        Evenement acq = p.creerEvenement(etat.getId(), "ACQ_ETAT", "Acquisition d'obligations d'État", null);

        assertThatThrownBy(() -> p.creerVersion(new VersionDto(acq.getId(), DEBUT, null, null, "g", List.of(
                new DefinitionSaisie("Acquisition", jrv.getId(), ecriture("x", "4711000", "5711000", tirage, "MONTANT").mouvements())))))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "JOURNAL_HORS_RUBRIQUE");

        EvenementVersion v = p.creerVersion(new VersionDto(acq.getId(), DEBUT, null, null, "g", List.of(
                new DefinitionSaisie("Acquisition", jpl.getId(), ecriture("x", "4711000", "5711000", tirage, "MONTANT").mouvements()))));
        activer(v);
        EcritureDto e = ecritures.generer(new DemandeGenerationDto("ACQ_ETAT", DEBUT, null, null, null, null, "g",
                Map.of("TIRAGE", new BigDecimal("200")))).getFirst();
        assertThat(e.codeJournal()).isEqualTo("JPL");

        // Un même journal peut servir à plusieurs rubriques.
        p.journauxRubrique(dec.getIdRubrique(), List.of(jpl.getId(), jrv.getId()));
        assertThat(p.tout().rubriques()).filteredOn(r -> r.getIdJournaux().contains(jpl.getId())).hasSize(2);
    }

    @Test
    void comptes_rattaches_a_la_rubrique_et_herites_par_les_sous_rubriques() {
        Long id4711 = idCompte("4711000"), id5711 = idCompte("5711000");
        Rubrique va = p.creerRubrique(null, "VAL_ACQ_C", "Valeur d'acquisition", null, null, List.of(id4711, id5711));
        Rubrique etat = p.creerRubrique(va.getId(), "VAL_ACQ_C_ETAT", "Obligations d'État", null, null, null);
        Evenement acq = p.creerEvenement(etat.getId(), "ACQ_C", "Acquisition", null);

        // Compte hérité du parent : accepté. Compte non rattaché : refusé.
        p.creerVersion(new VersionDto(acq.getId(), DEBUT, null, null, "g",
                List.of(ecriture("E", "4711000", "5711000", tirage, "MONTANT"))));
        assertThatThrownBy(() -> p.creerVersion(new VersionDto(acq.getId(), DEBUT, null, null, "g",
                List.of(ecriture("E", "4711000", "5721000", tirage, "MONTANT")))))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "COMPTE_HORS_RUBRIQUE");

        // Un niveau plus bas peut ajouter un compte.
        p.comptesRubrique(etat.getId(), List.of(idCompte("5721000")));
        p.creerVersion(new VersionDto(acq.getId(), LocalDate.of(2027, 1, 1), null, null, "g",
                List.of(ecriture("E", "4711000", "5721000", tirage, "MONTANT"))));

        // Rubrique sans aucun compte dans la chaîne : tous les comptes restent permis.
        brouillon(DEBUT, null, List.of(ecriture("E", "6311000", "4011000", commissions, "MONTANT")));
    }

    private Long idCompte(String numero) {
        return p.tout().comptes().stream().filter(c -> c.getNumero().equals(numero)).findFirst().orElseThrow().getId();
    }

    @Test
    void circuit_complet_puis_generation() {
        EvenementVersion v = brouillon(DEBUT, null, List.of(ecriture("Décaissement", "4711000", "5711000", tirage, "MONTANT")));
        assertThat(v.getStatut()).isEqualTo(StatutVersion.BROUILLON);
        assertThat(v.getNumeroVersion()).isEqualTo(1);

        activer(v);
        assertThat(p.historique(v.getId())).extracting(h -> h.getStatutApres())
                .containsExactly(StatutVersion.BROUILLON, StatutVersion.TRANSMIS, StatutVersion.VERIFIE, StatutVersion.ACTIF);

        List<EcritureDto> res = ecritures.generer(demande(LocalDate.of(2026, 11, 20), Map.of("TIRAGE", new BigDecimal("125000000"))));
        assertThat(res).hasSize(1);
        EcritureDto e = res.getFirst();
        assertThat(e.reference()).matches("EC-2026-\\d{5}");
        assertThat(e.statut()).isEqualTo("BROUILLON");
        assertThat(e.equilibree()).isTrue();
        assertThat(e.mouvements()).extracting(EcritureDto.MouvementDto::compteGeneral).containsExactly("4711000", "5711000");
        assertThat(e.totalDebit()).isEqualByComparingTo("125000000");

        EcritureDto validee = ecritures.valider(e.id(), "comptable");
        assertThat(validee.statut()).isEqualTo("VALIDEE");
        assertThat(validee.validePar()).isEqualTo("comptable");
        assertThatThrownBy(() -> ecritures.annuler(e.id(), "comptable"))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "STATUT_INVALIDE");
    }

    @Test
    void plusieurs_ecritures_et_formule() {
        EvenementVersion v = brouillon(DEBUT, null, List.of(
                ecriture("Décaissement", "4711000", "5711000", tirage, "MONTANT"),
                new DefinitionSaisie("Commissions partagées", null, List.of(
                        new MouvementSaisi("6311000", Sens.D, commissions.getId(), "MONTANT", "XOF"),
                        new MouvementSaisi("4011000", Sens.C, commissions.getId(), "MONTANT * 0.5", "XOF"),
                        new MouvementSaisi("4012000", Sens.C, commissions.getId(), "MONTANT * 0.5", "XOF")))));
        activer(v);
        List<EcritureDto> res = ecritures.generer(demande(DEBUT,
                Map.of("TIRAGE", new BigDecimal("1000"), "COMMISSIONS", new BigDecimal("30"))));
        assertThat(res).hasSize(2);
        assertThat(res.get(1).mouvements()).extracting(EcritureDto.MouvementDto::montantCredit)
                .filteredOn(m -> m != null).allSatisfy(m -> assertThat(m).isEqualByComparingTo("15"));
    }

    @Test
    void desequilibre_refuse_des_la_saisie() {
        assertThatThrownBy(() -> brouillon(DEBUT, null, List.of(new DefinitionSaisie("Faux", null, List.of(
                new MouvementSaisi("4711000", Sens.D, tirage.getId(), "MONTANT", "XOF"),
                new MouvementSaisi("5711000", Sens.C, commissions.getId(), "MONTANT", "XOF"))))))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "ECRITURE_DESEQUILIBREE");
    }

    @Test
    void une_source_du_catalogue_sert_a_plusieurs_evenements() {
        Evenement remb = p.creerEvenement(dec.getIdRubrique(), "REMB_T", "Remboursement", null);
        EvenementVersion v = p.creerVersion(new VersionDto(remb.getId(), DEBUT, null, null, "gestionnaire",
                List.of(ecriture("Commission de remboursement", "6311000", "4011000", commissions, "MONTANT"))));
        assertThat(v.getDefinitions().getFirst().getMouvements().getFirst().getIdSourceValeur()).isEqualTo(commissions.getId());
        assertThatThrownBy(() -> p.creerSource("COMMISSIONS", "Doublon", null))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "DEJA_EXISTANT");
    }

    @Test
    void source_inactive_refusee_dans_une_version() {
        p.statutSource(commissions.getId(), com.dmplus.moteurcomptable.parametrage.entity.StatutReferentiel.INACTIF);
        assertThatThrownBy(() -> brouillon(DEBUT, null, List.of(ecriture("E", "6311000", "4011000", commissions, "MONTANT"))))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "SOURCE_INACTIVE");
    }

    @Test
    void une_seule_version_active_par_periode() {
        activer(brouillon(DEBUT, null, List.of(ecriture("E", "4711000", "5711000", tirage, "MONTANT"))));
        EvenementVersion v2 = brouillon(LocalDate.of(2027, 1, 1), null, List.of(ecriture("E", "4711000", "5721000", tirage, "MONTANT")));
        p.transition(v2.getId(), "TRANSMETTRE", null, "gestionnaire");
        p.transition(v2.getId(), "VERIFIER", null, "comptable");
        assertThatThrownBy(() -> p.transition(v2.getId(), "ACTIVER", null, "comptable"))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "PERIODE_DEJA_COUVERTE");
    }

    @Test
    void version_transmise_figee_et_rejet_avec_commentaire() {
        EvenementVersion v = brouillon(DEBUT, null, List.of(ecriture("E", "4711000", "5711000", tirage, "MONTANT")));
        p.transition(v.getId(), "TRANSMETTRE", null, "gestionnaire");
        assertThatThrownBy(() -> p.modifierBrouillon(v.getId(), new VersionDto(dec.getId(), DEBUT, null, null, "g",
                List.of(ecriture("E", "1", "2", tirage, "MONTANT")))))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "VERSION_FIGEE");
        assertThatThrownBy(() -> p.transition(v.getId(), "REJETER", " ", "comptable"))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "COMMENTAIRE_REQUIS");
        p.transition(v.getId(), "REJETER", "Mauvais compte", "comptable");
        assertThat(p.transition(v.getId(), "REMETTRE_EN_BROUILLON", null, "gestionnaire").getStatut()).isEqualTo(StatutVersion.BROUILLON);
    }

    @Test
    void generation_sans_version_active_ou_montant_manquant_refusee() {
        assertThatThrownBy(() -> ecritures.generer(demande(DEBUT, Map.of("TIRAGE", BigDecimal.TEN))))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "VERSION_INTROUVABLE");
        activer(brouillon(DEBUT, LocalDate.of(2026, 12, 31), List.of(ecriture("E", "4711000", "5711000", tirage, "MONTANT"))));
        assertThatThrownBy(() -> ecritures.generer(demande(LocalDate.of(2027, 1, 1), Map.of("TIRAGE", BigDecimal.TEN))))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "VERSION_INTROUVABLE");
        assertThatThrownBy(() -> ecritures.generer(demande(DEBUT, Map.of())))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "MONTANT_MANQUANT");
    }

    @Test
    void nouvelle_version_prend_le_relais_sans_trou_de_periode() {
        EvenementVersion v1 = brouillon(DEBUT, null, List.of(ecriture("E", "4711000", "5711000", tirage, "MONTANT")));
        activer(v1);
        LocalDate relais = LocalDate.of(2027, 1, 1);
        EvenementVersion v2 = brouillon(relais, null, List.of(ecriture("E", "4711000", "5721000", tirage, "MONTANT")));
        p.transition(v2.getId(), "TRANSMETTRE", null, "gestionnaire");
        p.transition(v2.getId(), "VERIFIER", null, "comptable");
        p.transition(v2.getId(), "ACTIVER", null, "comptable", true);

        assertThat(v1.getStatut()).isEqualTo(StatutVersion.ACTIF);
        assertThat(v1.getDateFinValidite()).isEqualTo(relais.minusDays(1));
        assertThat(p.historique(v1.getId())).extracting(h -> h.getAction()).contains("Clôture de période");
        // Une opération antidatée garde la règle de son époque ; une opération récente prend la nouvelle.
        assertThat(ecritures.generer(demande(LocalDate.of(2026, 12, 31), Map.of("TIRAGE", BigDecimal.TEN))).getFirst().numeroVersion()).isEqualTo(1);
        assertThat(ecritures.generer(demande(relais, Map.of("TIRAGE", BigDecimal.TEN))).getFirst().mouvements())
                .extracting(EcritureDto.MouvementDto::compteGeneral).containsExactly("4711000", "5721000");
    }

    @Test
    void meme_operation_comptabilisee_une_seule_fois() {
        activer(brouillon(DEBUT, null, List.of(ecriture("E", "4711000", "5711000", tirage, "MONTANT"))));
        EcritureDto premiere = ecritures.generer(demande(DEBUT, Map.of("TIRAGE", BigDecimal.TEN), "SIGAP-42")).getFirst();
        assertThatThrownBy(() -> ecritures.generer(demande(DEBUT, Map.of("TIRAGE", BigDecimal.TEN), "SIGAP-42")))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "OPERATION_DEJA_COMPTABILISEE");
        ecritures.annuler(premiere.id(), "comptable");
        assertThat(ecritures.generer(demande(DEBUT, Map.of("TIRAGE", BigDecimal.TEN), "SIGAP-42"))).hasSize(1);
    }

    @Test
    void version_active_non_utilisee_se_corrige_mais_pas_une_version_utilisee() {
        EvenementVersion v = brouillon(DEBUT, null, List.of(ecriture("E", "4711000", "5711000", tirage, "MONTANT")));
        activer(v);
        p.transition(v.getId(), "REMETTRE_EN_BROUILLON", "Mauvais compte", "gestionnaire");
        assertThat(v.getStatut()).isEqualTo(StatutVersion.BROUILLON);
        p.modifierBrouillon(v.getId(), new VersionDto(dec.getId(), DEBUT, null, null, "gestionnaire",
                List.of(ecriture("E", "4711000", "5721000", tirage, "MONTANT"))));
        activer(v);
        ecritures.generer(demande(DEBUT, Map.of("TIRAGE", BigDecimal.TEN)));
        assertThatThrownBy(() -> p.transition(v.getId(), "REMETTRE_EN_BROUILLON", null, "gestionnaire"))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "VERSION_UTILISEE");
    }

    @Test
    void retour_a_une_etape_precedente_du_circuit() {
        EvenementVersion v = brouillon(DEBUT, null, List.of(ecriture("E", "4711000", "5711000", tirage, "MONTANT")));
        activer(v);
        p.transition(v.getId(), "REVENIR_VERIFIE", null, "comptable");
        assertThat(v.getStatut()).isEqualTo(StatutVersion.VERIFIE);
        p.transition(v.getId(), "REVENIR_TRANSMIS", null, "comptable");
        assertThat(v.getStatut()).isEqualTo(StatutVersion.TRANSMIS);
        assertThat(p.historique(v.getId())).extracting(h -> h.getAction()).contains("Retour à l'étape Vérifié", "Retour à l'étape Transmis");
        p.transition(v.getId(), "VERIFIER", null, "comptable");
        p.transition(v.getId(), "ACTIVER", null, "comptable");
        ecritures.generer(demande(DEBUT, Map.of("TIRAGE", BigDecimal.TEN)));
        assertThatThrownBy(() -> p.transition(v.getId(), "REVENIR_VERIFIE", null, "comptable"))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "VERSION_UTILISEE");
    }

    @Test
    void date_de_fin_d_une_version_active() {
        EvenementVersion v = brouillon(DEBUT, null, List.of(ecriture("E", "4711000", "5711000", tirage, "MONTANT")));
        activer(v);
        ecritures.generer(demande(LocalDate.of(2026, 11, 15), Map.of("TIRAGE", BigDecimal.TEN)));
        assertThatThrownBy(() -> p.changerDateFin(v.getId(), LocalDate.of(2026, 11, 1), null, "comptable"))
                .isInstanceOf(MoteurException.class).hasFieldOrPropertyWithValue("code", "ECRITURES_APRES_FIN");
        p.changerDateFin(v.getId(), LocalDate.of(2026, 12, 31), "Fin d'exercice", "comptable");
        assertThat(v.getDateFinValidite()).isEqualTo(LocalDate.of(2026, 12, 31));
        assertThat(p.historique(v.getId())).extracting(h -> h.getAction()).contains("Date de fin modifiée");
        p.changerDateFin(v.getId(), null, null, "comptable");
        assertThat(v.getDateFinValidite()).isNull();
    }

    private EvenementVersion brouillon(LocalDate debut, LocalDate fin, List<DefinitionSaisie> defs) {
        return p.creerVersion(new VersionDto(dec.getId(), debut, fin, null, "gestionnaire", defs));
    }

    private void activer(EvenementVersion v) {
        p.transition(v.getId(), "TRANSMETTRE", null, "gestionnaire");
        p.transition(v.getId(), "VERIFIER", null, "comptable");
        p.transition(v.getId(), "ACTIVER", null, "comptable");
    }

    private static DefinitionSaisie ecriture(String lib, String debit, String credit, SourceValeur s, String formule) {
        return new DefinitionSaisie(lib, null, List.of(
                new MouvementSaisi(debit, Sens.D, s.getId(), formule, "XOF"),
                new MouvementSaisi(credit, Sens.C, s.getId(), formule, "XOF")));
    }

    private DemandeGenerationDto demande(LocalDate date, Map<String, BigDecimal> montants) {
        return demande(date, montants, "OP-" + java.util.UUID.randomUUID());
    }

    private DemandeGenerationDto demande(LocalDate date, Map<String, BigDecimal> montants, String referenceOperation) {
        return new DemandeGenerationDto(dec.getCode(), date, null, null, "PAGE_TEST", referenceOperation, "gestionnaire", montants);
    }
}
