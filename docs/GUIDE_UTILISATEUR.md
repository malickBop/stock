# Guide d'utilisation — GCM MASAE

Ce que doit faire chaque profil, et les actions à réaliser pour chacun des 26 modèles : voir le [guide par profil et par modèle](GUIDE_PROFILS_ET_MODELES.md).

## 1. Connexion et navigation

Connectez-vous avec l'identifiant et le mot de passe fournis par l'administrateur. À la première connexion, et après une réinitialisation par l'administrateur, la page **Mon mot de passe** s'ouvre : choisissez un mot de passe personnel (10 caractères minimum) avant d'accéder aux modules. Le bouton **Mot de passe** de l'en-tête permet de le changer à tout moment ; le changement ferme vos sessions ouvertes sur les autres postes.

**Sécurité de la session** :
- après **15 minutes sans activité** (souris, clavier, défilement), la plateforme vous déconnecte ; un avertissement s'affiche une minute avant, avec le bouton **Rester connecté** ;
- écran rabattu ou ordinateur en veille : au retour, si le délai est dépassé, la reconnexion est demandée ;
- la session est limitée à l'onglet : fermer l'onglet ou le navigateur déconnecte ;
- **Déconnexion** ferme la session sur tous vos postes ; une déconnexion automatique pour inactivité ne ferme que l'onglet concerné.

Le menu de gauche est organisé en modules :

| Groupe | Écrans |
|---|---|
| Pilotage | Tableau de bord, Circuits de validation |
| Opérations | Opérations d'entrée, Mouvements internes, Opérations de sortie, Autres opérations, Existant |
| États | Livre-journal et balance, Modèles réglementaires, Reddition des comptes |
| Administration | Référentiels, Utilisateurs (administrateur) |

Les données affichées sont limitées à votre périmètre (votre structure et les structures rattachées).

**Recherche et pagination** : les longues listes s'affichent par pages de 20 lignes (5 pour les recensements), avec les boutons « ‹ Précédent » et « Suivant › ». La zone **Rechercher** au-dessus de la liste, avec ses boutons **Rechercher** et **Effacer**, filtre les lignes dès la saisie (ou au clic sur Rechercher, ou avec Entrée) et indique le nombre de résultats : saisissez un ou plusieurs mots (n° de pièce, date au format jj/mm/aaaa, structure, nature, tiers, statut, n° d'inventaire, désignation…), sans tenir compte des accents ni des majuscules. Une ligne n'est retenue que si elle contient tous les mots. Listes concernées : opérations enregistrées (entrées, mouvements internes, sorties), circuits de validation, sorties provisoires, existant, recensements, réformes, certificats, patrimoine immobilier, acteurs, nomenclature des comptes et utilisateurs.

## 2. Tableau de bord

Filtrez par région, département, structure et exercice. Les listes « Alertes » et « Situation par structure » sont paginées (boutons Précédent / Suivant). Les indicateurs présentent la valeur de l'existant, les entrées et sorties de l'exercice et les alertes :
- pièces en attente de visa externe, de scan ou de validation finale (cliquez pour ouvrir la liste) ;
- sorties provisoires en cours et retours en retard ;
- stocks sous le seuil d'alerte ;
- compte à rebours jusqu'au 30 juin N+1 (dépôt du compte de gestion) et amende encourue en cas de retard ;
- commissions de réception non constituées.

## 3. Saisir une opération

1. Ouvrez le module (par exemple **Opérations d'entrée**) et choisissez l'opération (Réception, Don, Transfert…).
2. Renseignez la structure, la nature, la date, la pièce de référence (facture, bon de livraison, décision) et le tiers.
3. Ajoutez les lignes : compte de la nomenclature, désignation, unité, quantité, prix unitaire. Pour les mouvements internes et les sorties, sélectionnez le bien dans l'existant.
   Les pièces justificatives de la réception (facture, bon de livraison, marché…) sont jointes au scan du document signé, importé dans le circuit.
4. **Enregistrer et générer la pièce** : l'opération est créée et la pièce réglementaire (modèle n°1 à n°8) est générée en brouillon.
5. Pour corriger une erreur de saisie, le comptable ouvre l'opération et clique **Modifier les lignes** (ajout, modification ou suppression de lignes). C'est possible tant que la pièce est en brouillon et non signée ; le montant et le besoin de commission sont recalculés et la modification est tracée. Après la première signature, les lignes sont figées : rejeter la pièce ou annuler l'opération, puis ressaisir ; après validation, passer une écriture inverse.

Règles appliquées :
- à partir de **600 000 FCFA** (services centraux) ou **300 000 FCFA** (services déconcentrés), la réception est prononcée par la commission complète, avec visa du CBM (central) ou du CRF (déconcentré) ;
- en dessous de ces seuils, le PV de réception est signé par le comptable des matières puis validé par l'**ordonnateur délégué**, après import du scan : ni commission, ni visa CBM/CRF ;
- une **affectation** porte sur un bien entré en stock et en attente d'affectation ; une **mutation** sur un bien en service ;
- une sortie ne peut excéder la quantité disponible ; une **sortie provisoire** ne diminue pas l'existant comptable ;
- aucune saisie n'est possible sur un exercice clôturé.

### Transferts entre structures

Un transfert vers une autre structure (sortie définitive « Transfert émis » ou mutation vers une autre structure) suit le circuit de sa pièce chez l'émetteur. À la validation, seule la **sortie** est passée chez l'émetteur ; une entrée « Transfert reçu » est créée **en attente** chez la structure destinataire, signalée par une alerte sur son tableau de bord.

Le comptable destinataire ouvre cette entrée et :
- **Confirme la réception** : les biens entrent dans son existant (en attente d'affectation) et son livre-journal ;
- ou **Refuse la réception** avec un motif : les biens sont réintégrés dans l'existant de l'émetteur.

Une entrée de transfert reçu ne peut être ni validée directement ni annulée.

### Sorties provisoires et retours

Une **sortie provisoire** (prêt, location, réparation, exposition — art. 54) exige un réceptionnaire ; la date de retour prévue est facultative. Elle suit le circuit du **modèle n°4** (signatures du comptable et de l'ordonnateur, visa du réceptionnaire et scan enregistrés par le comptable, validation finale par l'ordonnateur délégué) ; à la validation, la quantité passe en « sortie provisoire » sans diminuer l'existant.

L'écran **Sorties provisoires en cours** (menu Opérations, ou indicateur du tableau de bord) liste pour chaque sortie : réceptionnaire, date de retour prévue, jours de retard, et par bien les quantités sorties, retournées et restant à retourner. Filtres : non soldées, en cours, partiellement retournée, en retard, soldée.

1. Cliquez **Enregistrer le retour** : le formulaire est pré-rempli avec le reste à retourner ; réduisez les quantités pour un retour partiel.
2. Le comptable ouvre le retour et clique **Valider le retour** : les biens sont réintégrés en attente d'affectation.
3. La sortie est **soldée** quand tous ses biens sont revenus ; elle disparaît alors des alertes.

Un retour ne peut porter que sur les biens de la sortie d'origine et ne peut excéder le reste à retourner (les retours en attente de validation sont déduits). Une sortie dont la date de retour prévue est dépassée déclenche une alerte critique ; une sortie sans date de retour n'est jamais signalée en retard.

## 4. Circuit de validation hybride

Sortie définitive (modèle n°3) : le comptable saisit le **nom du réceptionnaire**, signe, enregistre le visa du réceptionnaire, importe le scan signé et visé ; l'**ordonnateur délégué** valide.

Bordereau d'affectation (modèle n°7) et autres pièces signées par le **détenteur** : le détenteur n'a pas besoin de compte. Le comptable imprime la pièce, le détenteur la signe sur papier, puis le comptable clique **Signer** au titre « Détenteur » (la signature est enregistrée au nom du détenteur de l'opération) et importe le scan signé.

Ouvrez la pièce depuis **Circuits de validation** ou depuis l'opération. Le bandeau d'étapes indique l'état et l'encadré **Conditions de passage** liste ce qui reste à faire.

| Étape | Action | Acteur |
|---|---|---|
| Brouillon | Télécharger le PDF/DOCX, imprimer, faire signer ; **Signer** pour enregistrer chaque signature (membres de commission, comptable). La liste « Qualité du signataire » ne propose que les qualités encore attendues que l'utilisateur peut signer : un membre de la commission ne signe qu'en son nom, dans le rôle où il est désigné (son compte doit être rattaché à cet acteur) ; le comptable enregistre les signatures papier des autres membres | Comptable, membres de la commission |
| Signé (commission) | **Transmettre pour visa** | Comptable |
| En attente de visa externe | **Enregistrer un visa** (CBM pour un service central, CRF pour un service déconcentré, DGB…) avec référence, date et scan éventuel. Le CBM ou le CRF n'agit pas dans la plateforme : il signe physiquement dans l'espace qui lui est réservé sur le PV imprimé, puis le comptable enregistre son visa et importe le scan | Comptable |
| — | **Importer le scan** de la pièce signée et visée, avec les pièces justificatives (PDF ou image, plusieurs fichiers possibles). Tant que le document n'est pas validé, le bouton reste disponible pour ajouter d'autres pièces. Sous le seuil de la commission (600 000 FCFA en service central, 300 000 FCFA en service déconcentré), aucun visa n'est attendu : seul ce bouton est proposé | Comptable |
| Scan importé | **Validation finale** : l'opération impacte le stock et le livre-journal | Ordonnateur |
| Validé | **Archiver** | Comptable / ordonnateur |

À tout moment avant validation, une pièce peut être **rejetée** avec un motif, puis **reprise** pour correction. Chaque action est tracée dans l'historique ; les pièces jointes sont horodatées et identifiées par leur empreinte SHA-256.

## 5. Existant

L'écran **Existant** présente chaque bien : quantités en attente d'affectation, en service, en sortie provisoire, proposées à la réforme, valeur, détenteur et état. Cliquez sur un bien pour afficher sa **fiche de stock** et, si vous êtes comptable ou magasinier, définir son seuil d'alerte. Exports Excel et CSV disponibles.

### Reprise des états antérieurs

Menu États › Reprise des états antérieurs (comptable principal ou secondaire). Ce module intègre à l'existant un classeur Excel (.xlsx ou .xls) tenu avant la plateforme, par exemple une fiche des entrées et des sorties d'immobilisations.

1. **Import** : choisir le service et le classeur, puis « Importer et analyser ». Le fichier original est conservé et reste téléchargeable depuis la liste des reprises.
2. **Tableaux et colonnes** : la plateforme repère dans chaque feuille la ligne des titres. Deux tableaux côte à côte, séparés par une colonne vide, sont lus séparément. Pour chaque tableau, vérifier :
   - la nature : entrées, sorties ou « ne pas reprendre » ;
   - la colonne de chaque information : désignation, quantité, prix unitaire, valeur, date, n° de bon, fournisseur ou détenteur, référence, immatriculation ou n° de série ;
   - la désignation par défaut, utilisée quand le tableau n'a pas de colonne de désignation (par exemple « MOTOCYCLETTES »).
3. **Aperçu** : « Calculer l'aperçu » applique les règles suivantes.
   - Les lignes sans n° de bon appartiennent au bon de la ligne du dessus.
   - Les lignes de total et les titres répétés sont ignorés.
   - Chaque sortie est déduite de l'entrée dont la désignation est la plus proche, de préférence au même prix unitaire.
   - Les points à vérifier sont listés : sortie sans entrée correspondante, rapprochement par le seul prix, valeur différente de quantité × prix unitaire, ligne incomplète.
4. **Comptes** : chaque article restant doit avoir un compte de la nomenclature. La plateforme en propose un d'après la désignation ou d'après une reprise précédente ; il reste modifiable.
5. **Intégration** : choisir la date de reprise (dans l'exercice ouvert), puis « Intégrer à l'existant ». Les quantités restantes entrent dans l'existant du service par une entrée « report à nouveau », validée sans circuit de signature. Chaque bien garde la date d'acquisition d'origine, son immatriculation ou n° de série, et en observation le n° du bon d'entrée et le fournisseur. Un même classeur ne peut être intégré qu'une fois par service.

## 6. Autres opérations

- **Recensement** : ouvrez un recensement (les quantités théoriques sont reprises de l'existant), saisissez les quantités physiques, enregistrez, puis clôturez. Les excédents deviennent des entrées et les manquants des sorties définitives après validation de la pièce.
- **Réforme** : proposez les biens hors d'usage, puis exécutez la décision (vente avec produit et quittance, destruction, cession).
- **Certificats administratifs** : constatez une perte, un vol, une destruction ou une consommation ; la sortie correspondante suit le circuit de validation.
- **Patrimoine immobilier** : enregistrez les propriétés bâties, non bâties et les bâtiments pris à bail ; éditez les fiches des propriétés bâties, non bâties et des bâtiments pris à bail (modèles n°16 à 18).

## 7. États et reddition

- **Livre-journal et balance** : consultation par structure et exercice, export Excel, édition PDF des modèles n°10 et n°22. La balance signale tout déséquilibre (existant début + entrées − sorties ≠ existant fin).
- **Modèles réglementaires** : téléchargement des 26 modèles, vierges ou pré-remplis pour les états calculés. Le **grand-livre (modèle n°12)** est tenu matière par matière, comme le classeur GrandLivre : une page par matière (compte et désignation), avec en tête la nature de l'unité, le compte et l'intitulé, puis l'existant au 1er janvier, chaque entrée et sortie définitive avec l'existant courant, les sorties provisoires pour mémoire avec leur date de retour, et les totaux. Des articles différents d'un même compte (par exemple véhicules et matériel informatique) ne sont jamais cumulés. Le livre-journal (modèle n°11) et le grand-livre ne portent pas de cadre de signature. Les en-têtes des 26 modèles portent leur numéro (« Modèle N° … ») sans références d'articles de l'Instruction.
- **Reddition des comptes** : préparez le compte de gestion (modèle n°24), le compte central (n°25), le bordereau de centralisation (n°23) ou le compte administratif (n°26). La pièce générée suit le circuit de validation jusqu'au dépôt, au plus tard le **30 juin N+1**.

## 8. Référentiels

Consultez les structures, les acteurs et leurs fonctions, les commissions de réception, la nomenclature et les seuils. L'administrateur peut nommer un acteur (le cumul ordonnateur/comptable est refusé), constituer la commission annuelle, ajuster les seuils et ouvrir ou clôturer les exercices.
