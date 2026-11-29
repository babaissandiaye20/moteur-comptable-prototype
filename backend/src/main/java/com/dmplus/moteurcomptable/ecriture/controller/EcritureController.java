package com.dmplus.moteurcomptable.ecriture.controller;

import com.dmplus.moteurcomptable.ecriture.dto.DemandeGenerationDto;
import com.dmplus.moteurcomptable.ecriture.dto.EcritureDto;
import com.dmplus.moteurcomptable.ecriture.service.EcritureService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** Les URL des écritures. Aucune règle métier ici : tout est dans EcritureService. */
@RestController
@RequestMapping("/api/ecritures")
public class EcritureController {

    private final EcritureService service;

    public EcritureController(EcritureService service) {
        this.service = service;
    }

    /** Génère les écritures d'un événement : une par définition de la version active. */
    @PostMapping("/generer")
    @ResponseStatus(HttpStatus.CREATED)
    public List<EcritureDto> generer(@RequestBody DemandeGenerationDto d) {
        return service.generer(d);
    }

    @GetMapping
    public List<EcritureDto> lister() {
        return service.lister();
    }

    @GetMapping("/{id}")
    public EcritureDto detail(@PathVariable Long id) {
        return service.detail(id);
    }

    @PostMapping("/{id}/valider")
    public EcritureDto valider(@PathVariable Long id, @RequestBody Utilisateur d) {
        return service.valider(id, d.utilisateur());
    }

    @PostMapping("/{id}/annuler")
    public EcritureDto annuler(@PathVariable Long id, @RequestBody Utilisateur d) {
        return service.annuler(id, d.utilisateur());
    }

    public record Utilisateur(String utilisateur) {}
}
