# VieneTest · API locale de démonstration

Le sujet est dans **vienetest-web/README-test-competence.md**. L’API est fournie pour l’exercice frontend. Aucune modification du serveur n’est attendue. Une instance représente un seul compte fictif partagé entre toutes ses sessions. Réservez-la à votre poste et utilisez des données fictives.

## Démarrage au choix

Depuis ce dossier, avec un JDK 21 et Maven 3.9 installés, lancez la version H2 en mémoire. Les données disparaissent à l’arrêt.

```sh
mvn spring-boot:run
```

Vous pouvez aussi utiliser Docker avec Compose v2 sans installer Java. Cette variante utilise PostgreSQL 16 et conserve les données dans un volume.

```sh
docker compose up --build
```

N’exécutez qu’une variante à la fois. Attendez le message « Started LessonApplication ». La racine http://127.0.0.1:8083/api/profile renvoie 401 sans session. C’est normal. Lancez ensuite le frontend et passez par le navigateur sur le port Astro. Arrêtez avec Ctrl+C puis, pour Docker, `docker compose down`. Les tests autonomes se lancent avec `mvn test` sur H2.

## Contrat HTTP

Utilisez les chemins relatifs ci-dessous via le proxy Astro. Le navigateur conserve le cookie de session HTTP. Envoyez les corps en JSON avec Content-Type application/json. Succès 200. La déconnexion renvoie un corps vide.

| Méthode | Route | Entrée | Réponse |
| --- | --- | --- | --- |
| POST | /api/session | aucune | Ouvre la session et retourne le profil |
| DELETE | /api/session | aucune | Ferme la session |
| GET | /api/profile | aucune | Profil courant |
| PUT | /api/profile | profil complet | Profil enregistré |
| GET | /api/addresses | aucune | Tableau, initialement vide |
| POST | /api/addresses | adresse sans id ni primary | Tableau actualisé |
| PUT | /api/addresses/{id}/primary | aucune | Tableau actualisé |
| DELETE | /api/addresses/{id} | aucune | Tableau actualisé |
| POST | /api/reset | aucune | Efface le carnet et restaure le profil initial, retourné dans la réponse |

Hors /api/session, une session est requise. Le nom est obligatoire (80 caractères maximum). La date est une date civile sans heure, au plus tard aujourd’hui.

```json
{"name":"Camille Martin","birthday":"2001-06-15"}
```

Exemple d’adresse à envoyer

```json
{"street":"1 rue du Pont","city":"Nice","postalCode":"06000","country":"FR"}
```

Exemple de tableau retourné. Utilisez les identifiants fournis, ils peuvent changer après une réinitialisation.

```json
[{"id":7,"street":"1 rue du Pont","city":"Nice","postalCode":"06000","country":"FR","primary":true}]
```

Les règles du carnet sont précisées dans le sujet web. Les erreurs métier prennent cette forme, avec field vide si le problème est général.

```json
{"message":"Code postal invalide pour ce pays.","field":"postalCode"}
```

400 indique une saisie invalide, 401 une session absente ou expirée, 404 un identifiant inconnu, 409 un conflit métier. Les erreurs simulées interrompent l’action avant écriture.

## Simulation

Le client fourni transmet le choix de l’écran dans l’en-tête X-Demo pour le profil et les adresses. Les valeurs sont slow (3 secondes), 400 (champ postalCode), 401 (invalide vraiment la session), 409 et 500. Le choix reste actif jusqu’au retour en mode Normal. Pour simuler une coupure, utilisez le mode hors connexion du navigateur après ouverture de session. Le bouton de réinitialisation agit sur tout le compte local.
