# TAPAY Cartographie — Documentation

Application Android indépendante (Kotlin, Jetpack Compose, Room + SQLCipher). Package : `bi.tapay.platform.cartography`.
**Authentification : à ajouter plus tard.** Pour l'instant l'application s'ouvre directement.

## 1. À quoi sert l'application
Elle définit le **réseau de bus** : les **lignes**, leurs **arrêts**, leur **position GPS** et leur **tarif**.
Ces informations sont ensuite utilisées par **TAPAY Mobile** (suivi, achat de trajets) et **TAPAY Validator** (calcul du prix à bord).
Elle correspond aux tables `BusRoute` et `BusStop` du schéma serveur.

## 2. Comment ça marche (en 5 étapes)
```
 1. Créer une ligne ──► 2. Ajouter ses arrêts ──► 3. Les mettre dans l'ordre
                                                        │
 5. Partager (fichier JSON + serveur) ◄── 4. Calcul automatique du GPS et des km
```
1. **Créer une ligne** (onglet *Lignes*) : code (proposé : R001, R002…), départ, arrivée.
2. **Ajouter les arrêts** (onglet *Arrêts*) : code (proposé : R001-S01…), nom, GPS, tarif depuis le départ.
3. **Mettre dans l'ordre** avec les flèches : le 1er arrêt est le départ, le dernier est l'arrivée.
4. **Calcul automatique** : le GPS de départ et d'arrivée et les kilomètres de la ligne se recalculent à chaque changement d'arrêt.
5. **Partager** (onglet *Échange*) : export du fichier `tapay_lines.json` et synchronisation avec le serveur.

### Chemin de chaque action (toujours le même)
```
Écran ──► CartoVM ──► RouteRules (vérifie)  ──► Base chiffrée (enregistre)
                                                    │
                          Recalcul GPS + km ◄───────┤
                                                    ▼
                                     File d'attente (outbox) ──► Serveur, dès qu'il y a du réseau
```

## 3. Modèle de données (schéma serveur)
**BusRoute — ligne** (`data/Entities.kt`)
| Champ | Rôle | Saisi ou calculé |
|---|---|---|
| `bus_route_id` | identifiant unique (UUID) | automatique |
| `route_code` | code unique, ex. R001 (ne change plus après création) | saisi / proposé |
| `starting_route`, `arrival_route` | noms du départ et de l'arrivée | saisi |
| `starting_latitude`, `starting_longitude` | GPS du premier arrêt actif | **calculé** |
| `arrival_latitude`, `arrival_longitude` | GPS du dernier arrêt actif | **calculé** |
| `route_kilometer` | somme des distances entre arrêts consécutifs | **calculé** |
| `route_status` | `ACTIVE` ou `INACTIVE` | interrupteur |
| `created_at`, `updated_at` | dates | automatique |

**BusStop — arrêt**
| Champ | Rôle | Saisi ou calculé |
|---|---|---|
| `bus_stop_id` | identifiant unique (UUID) | automatique |
| `route_code` | ligne à laquelle l'arrêt appartient | choisi |
| `bus_stop_code` | code unique, ex. R001-S01 | saisi / proposé |
| `bus_stop_name` | nom | saisi |
| `latitude`, `longitude` | position GPS | saisi ou « Utiliser ma position » |
| `position` | ordre sur la ligne (0, 1, 2…) | flèches |
| `fare` | **tarif en BIF depuis le départ** (extension) | saisi |
| `bus_stop_status` | `ACTIVE` ou `INACTIVE` | interrupteur |

> Le champ `fare` n'existe pas dans le schéma serveur : il est conservé car Mobile et Validator calculent les prix avec. **À confirmer** : champ sur l'arrêt, ou table de tarifs séparée.

## 4. Règles de gestion (`domain/RouteRules.kt`)
- Le code d'une ligne et le code d'un arrêt sont **uniques**.
- Départ et arrivée obligatoires ; latitude entre −90 et 90, longitude entre −180 et 180.
- Les positions sont toujours **0, 1, 2…** sans trou ni doublon (renumérotation automatique).
- **On ne supprime jamais** : on désactive. Les éléments inactifs ne sont pas exportés et ne comptent pas dans les kilomètres.
- Chaque modification met à jour `updated_at` et part dans la file de synchronisation.

## 5. Les écrans
| Onglet | Fichier | Fonctions |
|---|---|---|
| **Lignes** | `ui/RoutesScreen.kt` | Liste (code, départ → arrivée, nombre d'arrêts, km) ; créer ; modifier ; activer/désactiver ; toucher une ligne ouvre ses arrêts. |
| **Arrêts** | `ui/StopsScreen.kt` | Choisir la ligne ; liste ordonnée avec tarif, GPS et distance depuis l'arrêt précédent ; créer ; modifier ; monter/descendre ; activer/désactiver ; bouton « Utiliser ma position ». |
| **Échange** | `ui/ExchangeScreen.kt` | Carte de synchronisation (réseau, éléments en attente, interrupteur automatique, bouton *Mettre à jour*) ; **exporter** et **importer** le fichier JSON. |
| **Aide** | `ui/HelpScreen.kt` | Explication du fonctionnement dans l'application. |

## 6. Structure des fichiers
```
cartography/
├── CartoApp.kt          Ouvre la base chiffrée et démarre la synchronisation
├── MainActivity.kt      Écran unique ; captures d'écran désactivées
├── CartoVM.kt           Cerveau : enregistre, applique les règles, recalcule, exporte/importe
├── data/
│   ├── Entities.kt      Tables BusRoute et BusStop
│   ├── CDb.kt           Base Room + SQLCipher et requêtes
│   └── PassphraseProvider.kt   Clé de la base protégée par Android Keystore
├── domain/
│   ├── RouteRules.kt    Règles de gestion, codes proposés, recalcul GPS + km
│   ├── Geo.kt           Distance GPS entre deux points
│   ├── LinesJson.kt     Export / import du fichier JSON
│   └── SyncMapper.kt    Données envoyées au serveur (noms du schéma, snake_case)
├── sync/SyncKit.kt      File d'attente, détection du réseau, envoi automatique ou manuel
└── ui/
    ├── Root.kt          Point d'entrée + barre de navigation (emplacement prévu pour l'authentification)
    ├── RoutesScreen.kt, StopsScreen.kt, ExchangeScreen.kt, HelpScreen.kt
    ├── Components.kt    Champs, dialogues, pastille de statut
    ├── DesignKit.kt     Composants visuels communs aux 3 applications
    └── Theme.kt         Couleurs, formes, mode clair/sombre
```

## 7. Échanges avec les autres applications
- **Fichier `tapay_lines.json`** (voir `docs/CONTRACT.md` §2) : contient les champs du schéma serveur **et** les anciens champs (`id`, `name`, `routeId`, `lat`, `lng`, `seq`, `fare`), donc Mobile et Validator déjà installés le lisent sans changement. Seuls les éléments **actifs** sont exportés.
- **Import** : accepte le nouveau format et l'ancien ; fusion par identifiant (ce qui existe est mis à jour, le nouveau est ajouté).
- **Serveur** : entités envoyées `bus_route` et `bus_stop`, avec les noms de champs du schéma (voir `docs/CONTRACT.md` §5). L'adresse du serveur se règle dans `sync/SyncKit.kt` (`ApiConfig.BASE_URL`) ; vide = les données restent en attente, chiffrées.

## 8. Sécurité
- Base **chiffrée** (SQLCipher) ; la clé est générée au hasard et protégée par Android Keystore.
- Captures d'écran **désactivées**, sauvegarde cloud désactivée, trafic non chiffré interdit.

## 9. À faire plus tard
- **Authentification** de l'administrateur (emplacement prévu dans `ui/Root.kt`).
- Décision sur le **tarif** (champ ou table).
- Récupération des lignes depuis le serveur (aujourd'hui l'application envoie, elle ne télécharge pas).
