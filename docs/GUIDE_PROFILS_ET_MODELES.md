# Guide utilisateur par profil et par modèle — GCM MASAE

Ce guide indique, pour chaque profil, ce que l'utilisateur doit faire dans la plateforme, puis, pour chacun des 26 modèles réglementaires, les actions à réaliser et qui les réalise. Le fonctionnement détaillé des écrans est décrit dans le guide d'utilisation (`GUIDE_UTILISATEUR.md`).

L'administrateur peut retirer à un profil la consultation d'un module, une opération, un état ou un modèle (Référentiels › Habilitations par profil). Ce guide décrit les droits par défaut : si un menu ou un bouton n'apparaît pas, l'administrateur l'a désactivé pour votre profil.

## 1. Règles communes

- **Périmètre** : chacun voit sa structure et les structures qui lui sont rattachées. L'administrateur, l'ordonnateur principal, le comptable d'ordre et le contrôle voient tout le ministère.
- **Séparation des fonctions** : une même personne ne peut pas être à la fois ordonnateur et comptable. Le comptable qui a signé une pièce ne peut pas la valider en qualité d'ordonnateur.
- **Signature papier** : les pièces sont imprimées et signées à la main. Le comptable enregistre ensuite les signatures dans la plateforme et importe le scan de la pièce signée.
- **Seuils de la commission de réception** : 600 000 FCFA pour un service central, 300 000 FCFA pour un service déconcentré. À partir du seuil, la réception passe par la commission et le visa du CBM (central) ou du CRF (déconcentré). En dessous, ni commission ni visa : le comptable signe, importe le scan et les pièces justificatives, puis l'ordonnateur délégué valide.
- **Exercice clôturé** : aucune saisie ni validation n'est possible.

### Étapes d'une pièce (circuit de validation)

| Étape | Ce qu'il faut faire | Qui |
|---|---|---|
| Brouillon | Télécharger la pièce (PDF ou DOCX), l'imprimer, la faire signer, puis cliquer **Signer** pour chaque signature | Comptable ; membres de la commission ; ordonnateur selon le modèle |
| Signé | **Transmettre pour visa** | Comptable |
| En attente de visa externe | **Enregistrer un visa** (seulement si un visa est attendu), puis **Importer le scan** de la pièce signée et des pièces justificatives (plusieurs fichiers possibles) | Comptable |
| Scan importé | Ajouter si besoin d'autres pièces (**Importer le scan**), puis **Validation finale** : le stock et le livre-journal sont mis à jour | Validateur du modèle (§ 3) |
| Validé | **Archiver** | Comptable ou ordonnateur |

Avant la validation finale, le comptable ou l'ordonnateur peut **Rejeter** la pièce avec un motif ; le comptable la **Reprend** ensuite pour correction (nouvelle version, signatures et visas à refaire). L'encadré **Conditions de passage** de chaque pièce liste ce qui reste à faire.

## 2. Ce que fait chaque profil

### 2.1 Administrateur

- **Comptes** : créer les comptes nominatifs, attribuer les profils et la structure, rattacher chaque compte à son acteur, désactiver un compte, définir un nouveau mot de passe (ce qui débloque aussi un compte bloqué après 5 erreurs).
- **Référentiels** : services du ministère, nomenclature des comptes, seuils, exercices (ouverture, clôture), acteurs et nominations.
- **Commissions de réception** : constituer ou reconstituer la commission de 3 membres de chaque service, avec la décision de nomination (facultative).
- **Habilitations par profil** : cocher ou décocher, pour chaque profil, la consultation des modules, les opérations, les états et les modèles.
- **Interopérabilité** : créer et révoquer les clés d'accès des plateformes partenaires (guide d'administration, § 5).
- L'administrateur peut exécuter toutes les actions, mais il est réservé au paramétrage : les opérations courantes sont faites par les comptables et les ordonnateurs.

### 2.2 Ordonnateur principal, délégué ou secondaire

- **Présider la commission** de réception, de réforme et de recensement de son service, avec son propre compte (ou désigner un représentant), et signer en qualité de président.
- **Signer en qualité d'ordonnateur** les pièces qui l'exigent : bon de sortie provisoire (n°4), bordereau de mutation (n°8), PV de recensement (n°20), certificat administratif (n°21), compte de gestion (n°24), compte administratif (n°26).
- **Valider** (validation finale) les pièces dont il est le validateur (§ 3). Sous le seuil, le PV de réception (n°1), ainsi que les bons de sortie définitive (n°3) et provisoire (n°4), sont validés par l'**ordonnateur délégué**.
- **Établir un certificat administratif** (perte, vol, destruction, consommation, régularisation).
- **Préparer le compte administratif** (n°26).
- **Commissions et acteurs** : constituer la commission de son service ; l'ordonnateur principal et l'ordonnateur délégué nomment les acteurs.
- **Rejeter** une pièce avant validation, avec un motif ; **archiver** une pièce validée.
- Consulter le tableau de bord, les circuits en attente, l'existant et les états.

### 2.3 Comptable principal et comptable secondaire des matières

C'est le profil qui saisit et fait avancer les pièces.

- **Saisir les opérations** : réception, don, legs, production, sortie définitive, sortie provisoire, retour, affectation, reprise, mutation, transfert.
- **Corriger les lignes** d'une opération tant que sa pièce est en brouillon et non signée.
- **Signer** en qualité de comptable des matières, siéger comme membre de la commission, et enregistrer les signatures papier des autres signataires (membres de la commission, détenteur).
- **Transmettre pour visa**, **enregistrer les visas** (CBM, CRF, DGB, inspecteur vérificateur, réceptionnaire) et **importer les scans** et les pièces justificatives.
- **Valider** les bordereaux d'affectation et de reprise (n°7) et les fiches d'inventaire contradictoire (n°13) ; **valider les retours** de sortie provisoire.
- **Classer les bons d'entrée** (n°2) produits automatiquement après chaque entrée.
- **Confirmer ou refuser** les transferts reçus d'une autre structure.
- **Recensement** : ouvrir, saisir les comptages, clôturer (le PV n°20 est alors généré, avec une fiche d'inventaire contradictoire n°13 par détenteur).
- **Réforme** : proposer les biens à réformer (PV n°5), puis exécuter la décision (vente, destruction ou cession, PV n°6).
- **Certificats administratifs** et **patrimoine immobilier** (bâti, non bâti, pris à bail).
- **Reprise des états antérieurs** : importer un classeur Excel tenu avant la plateforme et l'intégrer à l'existant.
- **Seuils d'alerte** des biens, **exports** Excel et CSV, **états** (livre-journal, grand-livre, balance, fiches).
- **Reddition** : préparer le compte de gestion (n°24) ; le comptable principal prépare aussi le bordereau de centralisation (n°23).
- **Comptable principal** : ouvrir un nouvel exercice et ajouter des comptes à la nomenclature.
- **Rejeter**, **reprendre** et **archiver** les pièces.

### 2.4 Comptable d'ordre

- Profil national : il voit tout le ministère.
- **Préparer** le bordereau de centralisation (n°23) et le **compte central des matières de l'État** (n°25), une fois les comptes de gestion validés.
- **Valider** les bordereaux d'affectation (n°7) et le compte central (n°25).
- **Clôturer l'exercice** (avec l'administrateur) et ajouter des comptes à la nomenclature.
- Transmettre, enregistrer les visas, importer les scans, rejeter, reprendre et archiver les pièces.

### 2.5 Magasinier-fichiste

- **Saisir les opérations** de mouvement (entrées, sorties, affectations…) et les documents de vérification du PV de réception. Le comptable poursuit ensuite le circuit.
- **Tenir le fichier des matières** (modèle n°10) et consulter les fiches de stock (n°9).

### 2.6 Membre de commission

- **Signer** les PV en son nom, dans le rôle où il est désigné (président ou membre), si son compte est rattaché à son acteur. Sinon, le comptable enregistre sa signature papier.
- **Saisir les comptages** d'un recensement.

### 2.7 Détenteur

- Pas de compte nécessaire. Il signe sur papier le bordereau d'affectation ou de reprise (n°7), le bordereau de mutation (n°8) et la fiche d'inventaire contradictoire (n°13). Le comptable clique **Signer** au titre « Détenteur » et importe le scan.
- S'il a un compte, il consulte les pièces de sa structure.

### 2.8 Contrôle (CBM, CRF, inspection)

- **Consultation seule**, sur tout le ministère : pièces, existant, états.
- Le contrôleur ne valide, ne vise et ne rejette rien dans la plateforme. Il signe physiquement la pièce imprimée, à l'emplacement prévu ; le comptable enregistre ensuite son visa et importe le scan.

### 2.9 Consultation

- Lecture seule des modules autorisés de sa structure : tableau de bord, pièces, existant, états.

### 2.10 Tableau récapitulatif

| Action | Admin | Ordonnateur | Comptable principal / secondaire | Comptable d'ordre | Magasinier | Membre de commission | Contrôle / Consultation |
|---|---|---|---|---|---|---|---|
| Saisir une opération | Oui | — | Oui | — | Oui | — | — |
| Signer une pièce | Oui | Ordonnateur, président | Comptable, membre ; signatures papier | — | — | En son nom | — |
| Transmettre, visas, scans | Oui | — | Oui | Oui | — | — | — |
| Validation finale | Oui | Selon le modèle | N°7, n°13, retours | N°7, n°13, n°25 | — | — | — |
| Recensement, réforme | Oui | Préside la commission | Oui | — | — | Comptages | — |
| Certificat administratif | Oui | Oui | Oui | — | — | — | — |
| Reddition | Oui | N°26 | N°24 (et n°23 pour le principal) | N°23, n°25 | — | — | — |
| Paramétrage, comptes, habilitations | Oui | — | — | — | — | — | — |
| Consultation | Tout | Périmètre | Périmètre | Tout | Périmètre | Périmètre | Contrôle : tout ; Consultation : périmètre |

## 3. Actions à faire pour chaque modèle

Les modèles sont de deux sortes :
- **Pièces** : elles sont créées par une opération et suivent le circuit de validation (§ 1).
- **États** : ils sont calculés à partir des écritures validées et se téléchargent à la demande (menu États › Modèles réglementaires, choix de la structure et de l'exercice, puis PDF ou DOCX).

Chaque modèle peut aussi être téléchargé **vierge** (PDF ou DOCX) depuis États › Modèles réglementaires.

### Pièces des opérations d'entrée et de sortie

**Modèle n°1 — Procès-verbal de réception**
- Création : Opérations d'entrée › Réception (achat) ; les dons, legs et productions suivent aussi ce circuit. Saisie par le comptable ou le magasinier. À la validation, le bon d'entrée (n°2) est produit.
- À partir du seuil : signatures du président de la commission (ordonnateur délégué ou secondaire, ou son représentant), des deux membres (comptable des matières, personne ressource) et du comptable ; transmission ; visa du CBM (central) ou du CRF (déconcentré) enregistré par le comptable ; import du scan et des pièces justificatives ; validation par un ordonnateur.
- Sous le seuil : signature du comptable ; transmission ; import du scan et des pièces justificatives (aucun visa) ; validation par l'ordonnateur délégué.
- Documents de vérification facultatifs (facture, bon de livraison, marché…) ajoutés ou retirés par le comptable ou le magasinier.
- Effet de la validation : entrée dans l'existant et au livre-journal.

**Modèle n°2 — Bon d'entrée dans l'existant**
- Création automatique, sans saisie :
  - à la validation finale du PV de réception (n°1) : achats, dons, legs, productions ;
  - à la confirmation d'un transfert reçu d'une autre structure (ou d'une mutation entre structures) par le comptable destinataire ;
  - au retour dans l'existant d'un transfert refusé par le destinataire.
- Pas de signature ni de visa dans la plateforme : la pièce est validée dès sa création, car l'entrée a déjà été contrôlée.
- Où la trouver : fiche de l'opération, rubrique « Modèle n°2 — Bon d'entrée dans l'existant », ou liste des circuits.
- Action : ouvrir la pièce, la télécharger en PDF ou DOCX, la faire signer sur papier et la classer avec les justificatifs. Aucun effet supplémentaire sur le stock (l'entrée a déjà été passée).

**Modèle n°3 — Bon de sortie définitive de l'existant**
- Création : Opérations de sortie › Sortie définitive (consommation, cession, transfert émis, perte, vol), par le comptable ou le magasinier.
- Le comptable saisit le nom du réceptionnaire et signe ; il transmet, enregistre le visa du réceptionnaire, importe le scan.
- Validation : ordonnateur délégué. Effet : sortie de l'existant. Pour un transfert émis, une entrée en attente est créée chez la structure destinataire, dont le comptable confirme ou refuse la réception.

**Modèle n°4 — Bon de sortie provisoire**
- Création : Opérations de sortie › Sortie provisoire (prêt, réparation, exposition, location). Réceptionnaire obligatoire ; date de retour facultative.
- Signatures du comptable et de l'ordonnateur ; transmission ; visa du réceptionnaire et scan enregistrés par le comptable.
- Validation : ordonnateur délégué. Effet : le bien passe en « sortie provisoire » sans quitter l'existant.
- Retour : écran Sorties provisoires en cours › **Enregistrer le retour**, puis le comptable **valide le retour**.

**Modèle n°7 — Bordereau d'affectation (et de reprise)**
- Création : Mouvements internes › Affectation (bien en attente d'affectation remis à un détenteur) ou Reprise (bien repris au détenteur ; un bordereau par détenteur).
- Signature du comptable ; signature papier du détenteur, enregistrée par le comptable ; transmission ; import du scan.
- Validation : comptable (principal, secondaire ou d'ordre). Pour une affectation comme pour une reprise, la fiche d'inventaire contradictoire (n°13) est alors produite avec le détenteur concerné.

**Modèle n°8 — Bordereau de mutation des matières**
- Création : Mouvements internes › Mutation (bien en service changeant de détenteur, de local ou de structure).
- Signatures du comptable, de l'ordonnateur et du détenteur (papier, enregistrée par le comptable) ; transmission ; import du scan.
- Validation : ordonnateur. Si le bien change de détenteur dans la même structure, la fiche d'inventaire contradictoire (n°13) est produite ; si la mutation va vers une autre structure, le bon d'entrée (n°2) est produit chez elle à la confirmation.

### Pièces des autres opérations

**Modèle n°5 — Procès-verbal de réforme des matières**
- Création : Autres opérations › Réforme › **Proposer une réforme** (comptable), en choisissant les biens hors d'usage.
- Signatures de la commission et du comptable ; transmission ; visas du CBM ou du CRF et de la DGB, enregistrés par le comptable ; import du scan.
- Validation : ordonnateur. Effet : les biens sont proposés à la réforme.

**Modèle n°6 — Procès-verbal de vente / destruction**
- Création : Autres opérations › Réforme › **Exécuter** (comptable), avec la décision (vente aux enchères avec produit et quittance, destruction, cession gratuite).
- Signatures de la commission et du comptable ; transmission ; import du scan.
- Validation : ordonnateur. Effet : sortie définitive des biens réformés.

**Modèle n°13 — Fiche d'inventaire individuel contradictoire**
- Création automatique, uniquement pour les matières du premier groupe :
  - à la validation finale d'un bordereau d'affectation (n°7) ou de mutation (n°8) vers un détenteur de la même structure : biens remis au nouveau détenteur ;
  - à la validation finale d'un bordereau de reprise (n°7) : biens rendus par le détenteur ;
  - à la clôture du comptage d'un recensement : une fiche par détenteur, avec les quantités constatées chez lui (plafonnées à celles qu'il détenait à l'ouverture, sans les unités en attente d'affectation) et les écarts éventuels en observation ; un bien non retrouvé y figure avec une quantité nulle et son manquant.
- Le n° du bon d'entrée d'origine est à compléter à la main.
- Où la trouver : fiche de l'opération (affectation, mutation, reprise), rubrique « Modèle n°13 — Fiche d'inventaire individuel contradictoire » ; pour un recensement, à côté du PV n°20 dans Autres opérations › Recensement.
- Actions du comptable :
  1. télécharger la fiche, vérifier les biens avec le détenteur et la faire signer sur papier ;
  2. cliquer **Signer** en qualité de comptable, puis au titre « Détenteur » ;
  3. **Transmettre**, puis **Importer le scan** de la fiche signée ;
  4. **Validation finale** par un comptable (principal, secondaire ou d'ordre).
- Aucun effet sur le stock : la fiche constate contradictoirement les biens détenus.

**Modèle n°20 — Procès-verbal de recensement**
- Création : Autres opérations › Recensement › **Ouvrir un recensement** (comptable) ; les quantités théoriques viennent de l'existant.
- Saisie des quantités physiques (comptable ou membre de la commission), puis **Clôturer et constater les écarts** : le PV est généré, ainsi qu'une fiche d'inventaire contradictoire (n°13) par détenteur.
- Signatures de la commission, du comptable et de l'ordonnateur ; transmission ; visa de l'inspecteur vérificateur enregistré par le comptable ; import du scan.
- Validation : ordonnateur. Effet : les excédents deviennent des entrées et les manquants des sorties.

**Modèle n°21 — Certificat administratif portant autorisation**
- Création : Autres opérations › Certificats administratifs › **Établir un certificat** (comptable ou ordonnateur) : perte, vol, destruction, consommation ou régularisation.
- Signature de l'ordonnateur ; transmission ; visa du CBM ou du CRF enregistré par le comptable ; import du scan.
- Validation : ordonnateur. Effet : sortie correspondante de l'existant.

### Pièces de la reddition des comptes

Menu États › Reddition des comptes. La préparation est refusée tant que des pièces de l'exercice sont encore en circuit ou que la balance n'est pas équilibrée. Dépôt au plus tard le **30 juin N+1**.

**Modèle n°23 — Bordereau de centralisation des procès-verbaux de recensement**
- Préparation : comptable principal ou comptable d'ordre. La pièce n'a pas de circuit de signature dans la plateforme : la télécharger, la faire signer et la transmettre.

**Modèle n°24 — Compte de gestion**
- Préparation : comptable principal ou secondaire, pour sa structure.
- Signatures du comptable et de l'ordonnateur ; transmission ; import du scan ; validation par l'ordonnateur.

**Modèle n°25 — Compte central des matières de l'État**
- Préparation : comptable d'ordre, une fois tous les comptes de gestion validés.
- Signature du comptable ; transmission ; import du scan ; validation par le comptable d'ordre ou l'ordonnateur principal.

**Modèle n°26 — Compte administratif**
- Préparation : ordonnateur.
- Signature de l'ordonnateur ; transmission ; import du scan ; validation par l'ordonnateur.

### États calculés

Ces états se téléchargent depuis États › Modèles réglementaires (ou depuis l'écran indiqué), après avoir choisi la structure et l'exercice. Ils ne se signent pas dans la plateforme : vérifier les chiffres, imprimer, faire signer si nécessaire et classer.

| Modèle | Contenu | Actions | Qui |
|---|---|---|---|
| N°9 — Fiche de stock | Entrées, sorties et stock de chaque matière | Contrôler les stocks ; la fiche d'un bien s'ouvre aussi depuis Existant | Comptable, magasinier |
| N°10 — Fichier des matières tenu par le magasinier | Mouvements par matière | Tenir et rapprocher avec le stock physique | Magasinier, comptable |
| N°11 — Livre-journal des matières | Écritures dans l'ordre chronologique | Vérifier les écritures de la période ; export Excel | Comptable |
| N°12 — Grand-livre des comptes | Une page par matière : existant au 1er janvier, entrées, sorties, existant | Contrôler chaque matière | Comptable |
| N°14 — Fiche de détenteur des matières | Biens confiés à un détenteur | Choisir le détenteur, imprimer et faire signer le détenteur | Comptable |
| N°15 — Fiche de consommation des stocks | Consommations de l'exercice | Contrôler les consommations | Comptable, magasinier |
| N°16 — Fiche des propriétés bâties | Immeubles bâtis | Tenir à jour le patrimoine immobilier ; bouton aussi dans Autres opérations › Patrimoine immobilier | Comptable |
| N°17 — Fiche des propriétés non bâties | Terrains | Idem | Comptable |
| N°18 — Fiche des bâtiments pris en bail | Bâtiments loués et loyers | Idem | Comptable |
| N°19 — Relevé récapitulatif des matières | Récapitulatif par compte | Joindre aux comptes de fin d'exercice | Comptable |
| N°22 — Balance générale des comptes | Existant début + entrées − sorties = existant fin, par compte | Vérifier l'équilibre avant la reddition ; corriger les anomalies signalées | Comptable |

## 4. Calendrier type d'un comptable

| Quand | Action |
|---|---|
| Chaque jour | Saisir les opérations ; faire avancer les pièces dans Circuits de validation ; traiter les alertes du tableau de bord (visas, scans, validations en attente, retours en retard, stocks sous le seuil) |
| Chaque mois | Vérifier le livre-journal (n°11) et la balance (n°22) ; relancer les sorties provisoires en retard |
| En début d'exercice | Vérifier la commission de réception du service (3 membres) |
| En fin d'exercice | Recensement (n°20) ; réformes (n°5 et n°6) ; balance équilibrée ; compte de gestion (n°24) |
| Avant le 30 juin N+1 | Dépôt du compte de gestion ; centralisation (n°23, n°25) et compte administratif (n°26) |
