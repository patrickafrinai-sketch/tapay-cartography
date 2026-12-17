# Contrat de communication TAPAY (identique dans les 3 projets)

Les trois applications sont **indépendantes** (aucun code partagé, chacune se compile seule).
Elles communiquent uniquement par les formats ci-dessous. **Ne jamais modifier un format sans prévenir les autres projets.**

| Projet | Package | Rôle |
|---|---|---|
| tapay-mobile | `bi.tapay.platform.mobile` | Application Client / Propriétaire / Agent |
| tapay-validator | `bi.tapay.platform.validator` | Terminal du bus (validation des passagers) |
| tapay-cartography | `bi.tapay.platform.cartography` | Administration des lignes et arrêts |

```
Cartographie ──(JSON lignes)──► Mobile / Validator
Mobile ──(QR véhicule)──► Validator (inscription du terminal)
Mobile ──(QR wallet / NFC HCE)──► Validator (validation d'un passager)
Validator / Mobile ◄──(API REST)──► Serveur TAPAY + banque
```

## 1. Identifiants lus par QR ou NFC
| Contenu | Format | Produit par | Lu par |
|---|---|---|---|
| Wallet | `TAPAY:<walletId>` | Mobile (QR du wallet, ou NFC HCE) | Validator, Mobile (paiement) |
| Carte NFC physique | `NFC-CARD:<UID en hexadécimal>` | Carte d'abonnement | Validator, Mobile |
| Véhicule | `TAPAY-VEH:<id>\|<plaque>\|<châssis>\|<ligneId>\|<ligneNom>\|<chauffeur>` | Mobile (Owner → Véhicules → QR) | Validator (inscription) |
| Badge admin | n'importe quel QR (seul son SHA-256 est gardé) | — | Cartographie |

**NFC (téléphone = carte)** : AID `F054415059`. Commande `SELECT` = `00 A4 04 00 05 F0 54 41 50 59`.
Réponse = texte `TAPAY:<walletId>` + `90 00`.

## 2. Lignes, arrêts, tarifs (fichier JSON)
Exporté par Cartographie, importé par Mobile (Profil) et Validator (Configuration). Seuls les éléments **actifs** sont exportés.
Chaque objet contient les champs du schéma serveur (snake_case) **et** les anciens champs, pour la compatibilité.
```json
{
  "format": "tapay-lines", "version": 2, "generated_at": 1767225600000,
  "routes": [ {
    "id": "uuid", "name": "Gitega – Bujumbura",
    "bus_route_id": "uuid", "route_code": "R001", "starting_route": "Gitega", "arrival_route": "Bujumbura",
    "starting_latitude": -3.4271, "starting_longitude": 29.9246, "arrival_latitude": -3.3822, "arrival_longitude": 29.3644,
    "route_kilometer": 112, "route_status": "ACTIVE", "created_at": 1767225600000, "updated_at": 1767225600000 } ],
  "stops": [ {
    "id": "uuid", "routeId": "uuid-de-la-ligne", "name": "Muramvya", "lat": -3.2667, "lng": 29.6167, "seq": 1, "fare": 3500,
    "bus_stop_id": "uuid", "route_code": "R001", "bus_stop_code": "R001-S02", "bus_stop_name": "Muramvya",
    "latitude": -3.2667, "longitude": 29.6167, "position": 1, "bus_stop_status": "ACTIVE",
    "created_at": 1767225600000, "updated_at": 1767225600000 } ]
}
```
- Anciens champs (lus par les versions déjà installées) : `id`, `name`, `routeId`, `lat`, `lng`, `seq`, `fare`.
- `fare` = tarif en BIF depuis le premier arrêt (**extension** du schéma serveur, à confirmer). `position`/`seq` = ordre sur la ligne (sens aller).
- Sens retour : tarif = tarif maximum de la ligne − `fare` de l'arrêt.

## 3. API serveur (à fournir pour la production)
| Méthode | Route | Utilisé par | Description |
|---|---|---|---|
| GET | `/agents/{code}` | Mobile | Annuaire des agents de la banque (200 `{name}` / 404) |
| POST | `/mfa/send` `{email}` | Mobile | Envoi du code MFA par email |
| POST | `/bank/debit` `{account, amount, pinProof}` | Mobile | Recharge depuis le compte lié |
| POST | `/owners/sync` `{email, nif, …}` | Mobile | Compte web du propriétaire |
| GET | `/transport/lines` | Mobile, Validator | Même JSON que le §2 |
| PUT | `/transport/lines` | Cartographie | Publication des lignes |
| GET | `/vehicles/{id}/position` | Mobile | Position GPS réelle des bus |
| GET | `/vehicles/{id}/driver` | Validator | Nom du chauffeur (synchro auto) |
| POST | `/terminals/register` `{vehicleId, validatorName}` | Validator | Enregistrement du terminal |
| POST | `/validations/check` `{walletRef, fare, count, vehicleId}` | Validator | Débit du wallet → `{result: OK|INSUFFICIENT|UNKNOWN, usedTrips}` |
| POST | `/validations/sync` `[ … ]` | Validator | Transactions PENDING → SYNCED |
| POST | `/daily-km/sync` `[{date, km, source}]` | Validator | Kilomètres journaliers |

Dans chaque application, l'accès au serveur passe par **une seule interface** (`domain/Backend.kt` ou `TerminalBackend`).
Le mode démo (`LocalBackend`) fonctionne hors-ligne ; pour la production il suffit d'écrire une implémentation HTTPS (avec certificate pinning).

## 4. Règles de compatibilité
- Tout nouveau champ est **facultatif** ; les lecteurs ignorent les champs inconnus.
- Séparateur du QR véhicule : `|` (les valeurs ne doivent pas en contenir).
- Montants en BIF (nombres), dates `yyyy-MM-dd`, horodatages en millisecondes.

## 5. Synchronisation hors-ligne → serveur (identique dans les 3 projets)
Principe : **enregistrer d'abord en local (SQLCipher), envoyer ensuite**. Chaque écriture locale ajoute une ligne dans la table chiffrée `outbox`.
L'envoi est **automatique** dès qu'il y a une connexion (écoute du réseau + WorkManager toutes les 15 min + envoi immédiat à chaque écriture si en ligne)
ou **manuel** avec le bouton **« Mettre à jour »**. Une ligne confirmée par le serveur passe à `SYNCED` ; sinon elle reste en attente et est réessayée
(délai exponentiel, 10 essais maximum). Les données ne sont jamais perdues, même après des jours hors-ligne.

### Requête
`POST {BASE_URL}/v1/sync/batch` — en-tête `Authorization: Bearer <jeton>` — HTTPS obligatoire.
```json
{
  "deviceId": "uuid-de-l-appareil",
  "items": [
    { "id": "uuid-unique-de-la-ligne", "entity": "transaction", "entityId": "12", "op": "UPSERT",
      "createdAt": 1767225600000, "payload": { "...": "..." , "_clientTs": 1767225600000 } }
  ]
}
```
- `id` sert de **clé d'idempotence** : le serveur ignore une ligne déjà reçue (renvoi après coupure).
- `op` = `UPSERT` ou `DELETE`. Conflits : **dernière écriture gagne** (`_clientTs`).
- Les lignes sont envoyées dans l'ordre de `createdAt`, par lots de 50.

### Réponse (2xx)
```json
{ "accepted": ["id1", "id2"], "rejected": [ { "id": "id3", "error": "motif" } ] }
```
Corps vide = tout accepté. Codes 401/403/5xx = nouvel essai plus tard ; autre 4xx = lignes refusées (comptées en échec).

### Entités envoyées
| Projet | `entity` |
|---|---|
| tapay-mobile | `user_profile`, `wallet`, `transaction`, `other_wallet`, `bank_link`, `vehicle`, `driver`, `report` |
| tapay-validator | `terminal`, `validation`, `daily_km`, `route`, `bus_stop` |
| tapay-cartography | `bus_route`, `bus_stop` (champs du schéma serveur, snake_case) |

**Jamais envoyés** : PIN, hash et sel du PIN, hash du PIN bancaire, codes de récupération, clé de la base.

### Où brancher le serveur (un seul endroit par projet)
Fichier `app/src/main/java/…/sync/SyncKit.kt` : `ApiConfig.BASE_URL` (laissé vide = mode hors-ligne), `ApiConfig.token()` et la classe `HttpSyncApi`
(adapter le format de requête/réponse aux vraies API).
