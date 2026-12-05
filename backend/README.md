# Moteur comptable · back

Spring Boot 4 (Java 21). Modèle du lead (tables `mc_*`) : un événement + sa version active à la date comptable = une écriture équilibrée par définition. Tables expliquées : `docs/tables.puml` et la page `tables.html` du front.

- Code : `src/main/java/com/dmplus/moteurcomptable/` rangé par fonctionnalité (`parametrage`, `ecriture`, `shared`).
- Documentation : `docs/` (schéma des tables, chaque colonne expliquée, paramétrage et fonctionnalités, critères d'acceptation, grille de retours Excel).
- Build GitHub : `.github/workflows/build.yml` (compilation, tests, image Docker).

## Base de données
Le schéma est le script SQL du lead, exécuté par Flyway au démarrage : `src/main/resources/db/migration/V1__modele_lead.sql`
(9 tables `mc_*`, contraintes, exclusion GiST, vue `v_mc_controle_equilibre`). `V2__grille_retours.sql` ajoute la table `retour`
de la grille de retours, hors moteur. Hibernate est en `validate` : il ne crée rien.

## Lancer en local (PostgreSQL dans Docker)
```bash
docker run -d --name moteur-pg -e POSTGRES_DB=moteur -e POSTGRES_USER=moteur -e POSTGRES_PASSWORD=moteur \
  -p 127.0.0.1:5442:5432 postgres:17-alpine
mvn package && PORT=8091 MOTEUR_DONNEES_DEMO=true java -jar target/moteur-comptable-*.jar   # + données d'exemple du lead
```
Les tests (`mvn verify`) lancent leur propre PostgreSQL avec Testcontainers : Docker doit tourner.

## Déployer sur Render
Docker (Dockerfile multi-étapes). Variables :

| Variable | Valeur |
|---|---|
| `SPRING_DATASOURCE_URL` | `jdbc:postgresql://<hôte-neon>/neondb?sslmode=require` |
| `SPRING_DATASOURCE_USERNAME` / `SPRING_DATASOURCE_PASSWORD` | identifiants Neon (secrets) |
| `MOTEUR_CORS_ORIGINES` | adresse du front, ex. `https://*.vercel.app` |
| `MOTEUR_DONNEES_DEMO` | `false` en production (base vide) |

Health check : `/api/sante`. Réveil : cron Render (`render.yaml`, payant) ou workflow GitHub `reveil-render.yml` (gratuit, variable `BACK_URL`).
