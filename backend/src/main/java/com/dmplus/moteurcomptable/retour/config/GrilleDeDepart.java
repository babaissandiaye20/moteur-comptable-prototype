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
            new String[]{"Rubriques", "Rubriques", "Créer une rubrique puis des sous-rubriques (ex. Valeur d'acquisition › Obligations › Obligations d'État)"},
            new String[]{"Rubriques", "Rubriques", "Créer un code qui existe déjà : refusé avec un message clair"},
            new String[]{"Rubriques", "Rubriques", "Ajouter une sous-rubrique sous une rubrique qui a des évènements : les évènements descendent d'un niveau"},
            new String[]{"Rubriques", "Rubriques", "Désactiver une rubrique : on ne peut plus lui rattacher de nouvel événement"},
            new String[]{"Journaux", "Journaux, puis Rubriques › Journaux", "Créer JPL, JRV… et les rattacher à une ou plusieurs rubriques"},
            new String[]{"Comptes", "Comptes", "Créer les comptes ; une version ne propose que les comptes actifs du référentiel"},
            new String[]{"Comptes", "Rubriques › Actions › Comptes", "Rattacher des comptes à une rubrique : la version ne propose plus que ceux-là (hérités par les sous-rubriques)"},
            new String[]{"Événements", "Évènements & schémas › ＋ Évènement", "Créer un événement : seules les rubriques du dernier niveau sont proposées"},
            new String[]{"Sources de valeur", "Sources de valeur", "Créer une source une fois (ex. TIRAGE) : elle sert à tous les événements"},
            new String[]{"Versions", "Évènements & schémas", "Chaque écriture choisit son journal parmi ceux de la rubrique (ou de ses parents)"},
            new String[]{"Versions", "Évènements & schémas", "Créer une version avec une date de début (date de fin facultative) : statut Brouillon"},
            new String[]{"Versions", "Évènements & schémas", "Une ligne a un compte, un sens, une source choisie dans la liste, une formule et une devise"},
            new String[]{"Versions", "Évènements & schémas", "Une écriture avec moins de deux mouvements : refusée"},
            new String[]{"Versions", "Évènements & schémas", "Débit et crédit qui ne prennent pas la même part d'une source : refusé avant l'enregistrement"},
            new String[]{"Versions", "Évènements & schémas", "Formule MONTANT * 0.5 : la ligne prend la moitié du montant"},
            new String[]{"Versions", "Évènements & schémas", "Plusieurs écritures dans une même version, chacune équilibrée séparément"},
            new String[]{"Versions", "Évènements & schémas", "Corriger un brouillon ; supprimer un brouillon"},
            new String[]{"Circuit", "Évènements & schémas", "Brouillon → Transmis → Vérifié → Actif : la frise suit le statut"},
            new String[]{"Circuit", "Évènements & schémas", "Rejeter une version transmise : le commentaire est obligatoire ; elle peut repasser en brouillon"},
            new String[]{"Circuit", "Évènements & schémas", "Une version transmise ne se modifie plus"},
            new String[]{"Circuit", "Évènements & schémas", "Activer une version alors qu'une autre est active sur la même période : refusé"},
            new String[]{"Circuit", "Évènements & schémas", "Expirer l'ancienne version puis activer la nouvelle : accepté"},
            new String[]{"Circuit", "Évènements & schémas", "Activer une nouvelle version alors que l'ancienne est active : l'ancienne s'arrête la veille, sans trou de période"},
            new String[]{"Circuit", "Évènements & schémas", "L'historique montre chaque étape : qui, quand, commentaire"},
            new String[]{"Génération", "Écritures comptables › ＋ Générer une écriture", "Le moteur prend la version active à la date comptable"},
            new String[]{"Génération", "Écritures comptables › ＋ Générer une écriture", "Date sans version active : refusé avec un message clair"},
            new String[]{"Génération", "Écritures comptables › ＋ Générer une écriture", "Générer deux fois la même référence d'opération : refusé (pas de doublon)"},
            new String[]{"Génération", "Écritures comptables › ＋ Générer une écriture", "Un champ par source de valeur de la version ; l'aperçu se remplit pendant la saisie"},
            new String[]{"Génération", "Écritures comptables › ＋ Générer une écriture", "Décaissement d'un tirage de 125 000 000 : 4711000 D / 5711000 C"},
            new String[]{"Génération", "Écritures comptables › ＋ Générer une écriture", "Version avec deux écritures : deux écritures générées, chacune équilibrée"},
            new String[]{"Génération", "Écritures comptables › ＋ Générer une écriture", "Montant manquant ou nul : refusé, rien n'est enregistré"},
            new String[]{"Écritures", "Écritures comptables", "Chaque écriture a une référence EC-2026-00001, garde sa version et son journal"},
            new String[]{"Écritures", "Écritures comptables", "Le détail montre les comptes, débit, crédit, totaux et le contrôle d'équilibre"},
            new String[]{"Écritures", "Écritures comptables", "Valider une écriture en brouillon : statut Validée, validée par…"},
            new String[]{"Écritures", "Écritures comptables", "Annuler une écriture en brouillon : statut Annulée, elle reste visible"},
            new String[]{"Écritures", "Écritures comptables", "Une écriture validée ne peut plus être validée ni annulée"},
            new String[]{"Écritures", "Mouvements comptables", "La liste des mouvements montre toutes les lignes, avec recherche par compte"},
            new String[]{"Ergonomie", "Évènements & schémas", "Le parcours en 3 étapes montre pour chaque évènement ce qui est fait et ce qui reste à faire"},
            new String[]{"Ergonomie", "Toute l'application", "Les écrans sont compréhensibles sans explication du développeur"},
            new String[]{"Ergonomie", "Toute l'application", "Les messages d'erreur disent quoi corriger"},
            new String[]{"Ergonomie", "Toute l'application", "Le vocabulaire (rubrique, journal, compte, événement, version, définition d'écriture, mouvement) correspond au métier"});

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
