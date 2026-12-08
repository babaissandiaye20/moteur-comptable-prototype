package com.dmplus.moteurcomptable.parametrage.controller;

import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.EvenementDto;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.SourceValeurDto;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.StatutDto;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.DateFinDto;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.TransitionDto;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.CompteDto;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.ComptesDto;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.JournalDto;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.JournauxDto;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.RubriqueDto;
import com.dmplus.moteurcomptable.parametrage.dto.ParametrageDtos.VersionDto;
import com.dmplus.moteurcomptable.parametrage.entity.Evenement;
import com.dmplus.moteurcomptable.parametrage.entity.EvenementVersion;
import com.dmplus.moteurcomptable.parametrage.entity.HistoriqueValidation;
import com.dmplus.moteurcomptable.parametrage.entity.SourceValeur;
import com.dmplus.moteurcomptable.parametrage.entity.Compte;
import com.dmplus.moteurcomptable.parametrage.entity.Journal;
import com.dmplus.moteurcomptable.parametrage.entity.Rubrique;
import com.dmplus.moteurcomptable.parametrage.service.ParametrageService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Les URL du paramétrage. Aucune règle métier ici : tout est dans ParametrageService. */
@RestController
@RequestMapping("/api/parametrage")
public class ParametrageController {

    private final ParametrageService service;

    public ParametrageController(ParametrageService service) {
        this.service = service;
    }

    @GetMapping
    public ParametrageService.Vue tout() {
        return service.tout();
    }

    @PostMapping("/rubriques")
    @ResponseStatus(HttpStatus.CREATED)
    public Rubrique creerRubrique(@RequestBody RubriqueDto d) {
        return service.creerRubrique(d.idParent(), d.code(), d.libelle(), d.description(), d.idJournaux(), d.idComptes());
    }

    @PutMapping("/rubriques/{id}/statut")
    public Rubrique statutRubrique(@PathVariable Long id, @RequestBody StatutDto d) {
        return service.statutRubrique(id, d.statut());
    }

    @PutMapping("/rubriques/{id}/journaux")
    public Rubrique journauxRubrique(@PathVariable Long id, @RequestBody JournauxDto d) {
        return service.journauxRubrique(id, d.idJournaux());
    }

    @PutMapping("/rubriques/{id}/comptes")
    public Rubrique comptesRubrique(@PathVariable Long id, @RequestBody ComptesDto d) {
        return service.comptesRubrique(id, d.idComptes());
    }

    @PostMapping("/comptes")
    @ResponseStatus(HttpStatus.CREATED)
    public Compte creerCompte(@RequestBody CompteDto d) {
        return service.creerCompte(d.numero(), d.libelle());
    }

    @PutMapping("/comptes/{id}/statut")
    public Compte statutCompte(@PathVariable Long id, @RequestBody StatutDto d) {
        return service.statutCompte(id, d.statut());
    }

    @PostMapping("/journaux")
    @ResponseStatus(HttpStatus.CREATED)
    public Journal creerJournal(@RequestBody JournalDto d) {
        return service.creerJournal(d.code(), d.libelle());
    }

    @PutMapping("/journaux/{id}/statut")
    public Journal statutJournal(@PathVariable Long id, @RequestBody StatutDto d) {
        return service.statutJournal(id, d.statut());
    }

    @PostMapping("/evenements")
    @ResponseStatus(HttpStatus.CREATED)
    public Evenement creerEvenement(@RequestBody EvenementDto d) {
        return service.creerEvenement(d.idRubrique(), d.code(), d.libelle(), d.description());
    }

    @PutMapping("/evenements/{id}/statut")
    public Evenement statutEvenement(@PathVariable Long id, @RequestBody StatutDto d) {
        return service.statutEvenement(id, d.statut());
    }

    @PostMapping("/sources")
    @ResponseStatus(HttpStatus.CREATED)
    public SourceValeur creerSource(@RequestBody SourceValeurDto d) {
        return service.creerSource(d.code(), d.libelle(), d.description());
    }

    @PutMapping("/sources/{id}/statut")
    public SourceValeur statutSource(@PathVariable Long id, @RequestBody StatutDto d) {
        return service.statutSource(id, d.statut());
    }

    @PostMapping("/versions")
    @ResponseStatus(HttpStatus.CREATED)
    public EvenementVersion creerVersion(@RequestBody VersionDto d) {
        return service.creerVersion(d);
    }

    /** Corriger un brouillon (dates, écritures, mouvements). Refusé après transmission. */
    @PutMapping("/versions/{id}")
    public EvenementVersion modifierBrouillon(@PathVariable Long id, @RequestBody VersionDto d) {
        return service.modifierBrouillon(id, d);
    }

    @DeleteMapping("/versions/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void supprimerBrouillon(@PathVariable Long id) {
        service.supprimerBrouillon(id);
    }

    /** Une étape du circuit : TRANSMETTRE, VERIFIER, REJETER, ACTIVER, EXPIRER, DESACTIVER, REMETTRE_EN_BROUILLON. */
    @PostMapping("/versions/{id}/transition")
    public EvenementVersion transition(@PathVariable Long id, @RequestBody TransitionDto d) {
        return service.transition(id, d.action(), d.commentaire(), d.utilisateur(), Boolean.TRUE.equals(d.cloturerPrecedente()));
    }

    @PutMapping("/versions/{id}/date-fin")
    public EvenementVersion changerDateFin(@PathVariable Long id, @RequestBody DateFinDto d) {
        return service.changerDateFin(id, d.dateFin(), d.commentaire(), d.utilisateur());
    }

    @GetMapping("/versions/{id}/historique")
    public List<HistoriqueValidation> historique(@PathVariable Long id) {
        return service.historique(id);
    }
}
