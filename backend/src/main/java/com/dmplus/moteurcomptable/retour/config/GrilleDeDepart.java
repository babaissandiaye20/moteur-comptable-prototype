package com.dmplus.moteurcomptable.retour.config;

import com.dmplus.moteurcomptable.retour.entity.Retour;
import com.dmplus.moteurcomptable.retour.entity.StatutRetour;
import com.dmplus.moteurcomptable.retour.repository.RetourRepository;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * La grille de retours de départ : ce que le testeur doit vérifier.
 * Chargée une seule fois, si la table est vide. Ce ne sont pas des données comptables.
 */
@Component
public class GrilleDeDepart implements ApplicationRunner {

    private static final List<String[]> POINTS = List.of(
            new String[]{"Types d'événements", "Paramétrer › Types d'événements", "Créer un type (ex. FMI, Opérations du FMI) : il apparaît dans la liste"},
            new String[]{"Types d'événements", "Paramétrer › Types d'événements", "Créer un code qui existe déjà : refusé avec un message clair"},
            new String[]{"Types d'événements", "Paramétrer › Types d'événements", "Désactiver un type : on ne peut plus lui rattacher de nouvel événement"},
            new String[]{"Événements", "Paramétrer › Événements", "Créer un événement rattaché à un type (ex. DEC_TIR, Décaissement d'un tirage)"},
            new String[]{"Sources de valeur", "Paramétrer › Événements", "Ajouter à l'événement les montants qu'il fournit (ex. TIRAGE, Montant du tirage)"},
            new String[]{"Versions", "Paramétrer › Versions", "Créer une version avec une date de début (date de fin facultative) : statut Brouillon"},
            new String[]{"Versions", "Paramétrer › Versions", "Une ligne a un compte, un sens, une source choisie dans la liste, une formule et une devise"},
            new String[]{"Versions", "Paramétrer › Versions", "Une écriture avec moins de deux mouvements : refusée"},
            new String[]{"Versions", "Paramétrer › Versions", "Débit et crédit qui ne prennent pas la même part d'une source : refusé avant l'enregistrement"},
            new String[]{"Versions", "Paramétrer › Versions", "Formule MONTANT * 0.5 : la ligne prend la moitié du montant"},
            new String[]{"Versions", "Paramétrer › Versions", "Plusieurs écritures dans une même version, chacune équilibrée séparément"},
            new String[]{"Versions", "Paramétrer › Versions", "Corriger un brouillon ; supprimer un brouillon"},
            new String[]{"Circuit", "Paramétrer › Versions", "Brouillon → Transmis → Vérifié → Actif : la frise suit le statut"},
            new String[]{"Circuit", "Paramétrer › Versions", "Rejeter une version transmise : le commentaire est obligatoire ; elle peut repasser en brouillon"},
            new String[]{"Circuit", "Paramétrer › Versions", "Une version transmise ne se modifie plus"},
            new String[]{"Circuit", "Paramétrer › Versions", "Activer une version alors qu'une autre est active sur la même période : refusé"},
            new String[]{"Circuit", "Paramétrer › Versions", "Expirer l'ancienne version puis activer la nouvelle : accepté"},
            new String[]{"Circuit", "Paramétrer › Versions", "L'historique montre chaque étape : qui, quand, commentaire"},
            new String[]{"Génération", "Générer des écritures", "Le moteur prend la version active à la date comptable"},
            new String[]{"Génération", "Générer des écritures", "Date sans version active : refusé avec un message clair"},
            new String[]{"Génération", "Générer des écritures", "Un champ par source de valeur de la version ; l'aperçu se remplit pendant la saisie"},
            new String[]{"Génération", "Générer des écritures", "Décaissement d'un tirage de 125 000 000 : 4711000 D / 5711000 C"},
            new String[]{"Génération", "Générer des écritures", "Version avec deux écritures : deux écritures générées, chacune équilibrée"},
            new String[]{"Génération", "Générer des écritures", "Montant manquant ou nul : refusé, rien n'est enregistré"},
            new String[]{"Écritures", "Écritures comptables", "Chaque écriture a une référence EC-2026-00001 et garde sa version"},
            new String[]{"Écritures", "Écritures comptables", "Le détail montre les comptes, débit, crédit, totaux et le contrôle d'équilibre"},
            new String[]{"Écritures", "Écritures comptables", "Valider une écriture en brouillon : statut Validée, validée par…"},
            new String[]{"Écritures", "Écritures comptables", "Annuler une écriture en brouillon : statut Annulée, elle reste visible"},
            new String[]{"Écritures", "Écritures comptables", "Une écriture validée ne peut plus être validée ni annulée"},
            new String[]{"Écritures", "Mouvements comptables", "Le journal des mouvements liste toutes les lignes, avec recherche par compte"},
            new String[]{"Ergonomie", "Toute l'application", "Les écrans sont compréhensibles sans explication du développeur"},
            new String[]{"Ergonomie", "Toute l'application", "Les messages d'erreur disent quoi corriger"},
            new String[]{"Ergonomie", "Toute l'application", "Le vocabulaire (type d'événement, événement, version, définition d'écriture, mouvement) correspond au métier"});

    private final RetourRepository retours;

    public GrilleDeDepart(RetourRepository retours) {
        this.retours = retours;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        List<Retour> existants = retours.findAllByOrderByOrdreAsc();
        boolean intacte = existants.stream().allMatch(r -> !r.isAjouteParTesteur()
                && r.getStatut() == StatutRetour.NON_TESTE && (r.getObservation() == null || r.getObservation().isBlank()));
        if (!existants.isEmpty() && intacte && existants.size() != POINTS.size()) {
            retours.deleteAllInBatch(); // personne n'a encore répondu : on repart de la grille actuelle
            retours.flush();
        } else if (!existants.isEmpty()) {
            // Grille déjà chargée : on remet à jour le texte des points de départ (statut et observation conservés).
            for (Retour r : existants) {
                if (!r.isAjouteParTesteur() && r.getOrdre() >= 1 && r.getOrdre() <= POINTS.size()) {
                    String[] p = POINTS.get(r.getOrdre() - 1);
                    r.reformuler(p[0], p[1], p[2]);
                }
            }
            return;
        }
        List<Retour> grille = new ArrayList<>();
        for (int i = 0; i < POINTS.size(); i++) {
            String[] p = POINTS.get(i);
            grille.add(new Retour(i + 1, p[0], p[1], p[2], false));
        }
        retours.saveAll(grille);
    }
}
