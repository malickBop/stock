# Manuel d'installation — Plateforme GCM du MASAE

Ce manuel décrit, pas à pas, l'installation de la plateforme de comptabilité des matières dans deux environnements :

- **Partie A — Réseau local** : un ordinateur Windows du ministère héberge la plateforme ; les agents l'ouvrent depuis leur poste avec l'adresse IP de cet ordinateur (ex. `http://192.168.1.50`). C'est l'environnement de test.
- **Partie B — Hébergement web chez SENUM** : un serveur Linux du centre de données héberge la plateforme, publiée sur Internet en HTTPS avec un nom de domaine (ex. `https://gcm.agriculture.gouv.sn`). C'est l'environnement de production.

Les deux environnements utilisent la même méthode : **Docker**. Docker construit et fait tourner trois « conteneurs » :

| Conteneur | Rôle | Données conservées (volume Docker) |
|---|---|---|
| `db` | Base de données PostgreSQL 16 | `pgdata` : toutes les données de la plateforme |
| `api` | Serveur applicatif (Java 17, Spring Boot) | `ged` : fichiers importés (scans, décisions, classeurs) |
| `web` | Interface web (Angular servie par nginx) | — |

Il n'est **pas nécessaire** d'installer Java, Node.js, Maven ni PostgreSQL sur la machine : Docker les télécharge et les fait tourner dans les conteneurs.

> **Règle d'or** : les données sont dans les volumes Docker `pgdata` et `ged`. Ne lancez **jamais** `docker compose down -v` ni « Delete volumes » dans Docker Desktop : cela efface définitivement toutes les données.

---

# Partie A — Installation sur un ordinateur Windows du réseau local

## A.1 Choisir l'ordinateur hôte

L'ordinateur hôte doit rester allumé pendant toute la période de test : choisissez un poste fixe, branché au réseau par câble, plutôt qu'un portable.

| Élément | Minimum | Recommandé |
|---|---|---|
| Système | Windows 10 64 bits version 22H2, ou Windows 11 64 bits (Pro, Entreprise ou Famille) | Windows 11 Pro |
| Processeur | 4 cœurs, avec virtualisation matérielle (Intel VT-x ou AMD-V) | 6 cœurs ou plus |
| Mémoire vive | 8 Go | 16 Go |
| Disque libre | 40 Go | 100 Go sur SSD |
| Réseau | Connexion filaire au réseau local du ministère | Adresse IP fixe |
| Internet | Nécessaire pendant l'installation (téléchargement d'environ 3 Go) | — |
| Compte | Un compte **administrateur** Windows pour l'installation | — |

> **Licence Docker Desktop** : Docker Desktop est gratuit pour les petites structures, mais Docker demande un abonnement payant aux organisations de plus de 250 personnes ou de plus de 10 millions de dollars de chiffre d'affaires. Vérifiez avec la DSI du ministère si un abonnement est nécessaire. L'annexe A.12 décrit une alternative gratuite : Docker Engine installé dans Ubuntu sous WSL.

## A.2 Vérifier la virtualisation

1. Ouvrez le **Gestionnaire des tâches** (Ctrl + Maj + Échap) › onglet **Performance** › **Processeur**.
2. La ligne **Virtualisation** doit indiquer **Activé**.
3. Si elle indique **Désactivé** : redémarrez l'ordinateur, entrez dans le BIOS/UEFI (touche F2, F10, Suppr ou Échap au démarrage selon le fabricant) et activez **Intel Virtualization Technology (VT-x)** ou **SVM Mode / AMD-V**. Enregistrez et redémarrez.

## A.3 Fixer l'adresse IP de l'ordinateur

Les agents accéderont à la plateforme par l'adresse IP de l'ordinateur : elle ne doit pas changer.

1. Relevez l'adresse actuelle : ouvrez **PowerShell** et tapez :
   ```powershell
   ipconfig
   ```
   Notez l'**Adresse IPv4** de la carte Ethernet (ex. `192.168.1.50`), le **Masque** et la **Passerelle par défaut**.
2. Demandez de préférence à l'administrateur réseau une **réservation DHCP** de cette adresse pour l'ordinateur (c'est la solution la plus propre).
3. À défaut, fixez l'adresse vous-même : **Paramètres › Réseau et Internet › Ethernet › Attribution d'adresse IP › Modifier › Manuel › IPv4 activé**. Saisissez l'adresse, le masque (ex. longueur de préfixe 24 pour 255.255.255.0), la passerelle et les serveurs DNS donnés par l'administrateur réseau. Choisissez une adresse hors de la plage distribuée automatiquement, sinon un autre poste pourrait la recevoir.

Dans la suite, l'adresse de l'ordinateur est notée **`192.168.1.50`** : remplacez-la par la vôtre.

## A.4 Déclarer le réseau comme « privé »

Windows bloque davantage les connexions entrantes sur un réseau « public ».

**Paramètres › Réseau et Internet › Ethernet** › cliquez sur le réseau › **Type de profil réseau : Privé**. Sur un poste joint au domaine du ministère, le profil est « Domaine » : ne changez rien.

## A.5 Empêcher la mise en veille

Si l'ordinateur se met en veille, la plateforme devient inaccessible. Dans PowerShell **en administrateur** (clic droit sur le menu Démarrer › **Terminal (administrateur)**) :

```powershell
powercfg /change standby-timeout-ac 0
powercfg /change hibernate-timeout-ac 0
```

L'écran peut s'éteindre, cela n'a pas d'effet sur la plateforme.

## A.6 Installer les logiciels

### A.6.1 WSL 2 (sous-système Linux de Windows)

Docker Desktop s'appuie sur WSL 2. Dans PowerShell **en administrateur** :

```powershell
wsl --install --no-distribution
```

Redémarrez l'ordinateur quand Windows le demande, puis, toujours en administrateur :

```powershell
wsl --update
wsl --status
```

`wsl --status` doit indiquer « Version par défaut : 2 ».

### A.6.2 Docker Desktop

1. Téléchargez **Docker Desktop for Windows (AMD64)** sur le site officiel : <https://www.docker.com/products/docker-desktop/>.
2. Lancez `Docker Desktop Installer.exe`. Laissez cochée l'option **Use WSL 2 instead of Hyper-V (recommended)**.
3. À la fin, redémarrez si demandé, puis lancez **Docker Desktop**. Acceptez les conditions d'utilisation. La création d'un compte Docker n'est pas obligatoire (« Skip »).
4. Dans Docker Desktop › **Settings** (roue dentée) :
   - **General** : cochez **Start Docker Desktop when you sign in to your computer**.
   - **Resources › Advanced** (si l'option apparaît) : au moins 4 Go de mémoire et 2 processeurs.
   - Cliquez **Apply & restart**.
5. Si les agents qui utiliseront cet ordinateur ne sont pas administrateurs, ajoutez leur compte au groupe `docker-users` (PowerShell en administrateur), puis fermez et rouvrez leur session Windows :
   ```powershell
   net localgroup docker-users "NOM_DU_COMPTE" /add
   ```
6. Vérifiez dans un PowerShell **normal** :
   ```powershell
   docker version
   docker compose version
   docker run --rm hello-world
   ```
   La dernière commande doit afficher « Hello from Docker! ».

### A.6.3 Git pour Windows

1. Téléchargez Git sur <https://git-scm.com/download/win> et installez-le avec les options par défaut.
2. Fermez et rouvrez PowerShell, puis vérifiez :
   ```powershell
   git --version
   ```

### A.6.4 Afficher les extensions de fichiers

Dans l'**Explorateur de fichiers** › **Affichage › Afficher › Extensions de noms de fichiers**. Cela évite d'enregistrer par erreur `.env.txt` au lieu de `.env`.

## A.7 Récupérer la plateforme

Dans PowerShell (normal) :

```powershell
New-Item -ItemType Directory -Force C:\GCM
cd C:\GCM
git clone -c core.autocrlf=false https://github.com/malickBop/stock.git
cd C:\GCM\stock
git log -1 --oneline
```

- L'option `core.autocrlf=false` garde les fichiers exactement comme dans le dépôt (fins de ligne Linux). Elle évite des erreurs dans les conteneurs Linux.
- `git log -1` affiche la version récupérée (la dernière de la branche `main`).

## A.8 Configurer la plateforme (fichier `.env`)

Le fichier `.env` contient les mots de passe et réglages de cette installation. Il n'est jamais envoyé sur GitHub.

### A.8.1 Générer des secrets

Dans PowerShell, collez la fonction suivante, puis appelez-la deux fois :

```powershell
function Nouveau-Secret([int]$octets) {
  $b = New-Object byte[] $octets
  [Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($b)
  [Convert]::ToBase64String($b)
}
Nouveau-Secret 24   # pour POSTGRES_PASSWORD
Nouveau-Secret 48   # pour GCM_JWT_SECRET
```

Copiez les deux valeurs affichées.

### A.8.2 Créer le fichier

```powershell
cd C:\GCM\stock
Copy-Item .env.example .env
notepad .env
```

Deux modes sont possibles pour le réseau local :

**Mode « test » (recommandé pour les essais des agents)** : les comptes de démonstration sont créés, un par rôle (administrateur, ordonnateurs, comptables, magasinier, contrôle). Contenu du fichier `.env` :

```ini
COMPOSE_PROJECT_NAME=gcm
POSTGRES_DB=gcm
POSTGRES_USER=gcm
POSTGRES_PASSWORD=<première valeur générée>
GCM_JWT_SECRET=<deuxième valeur générée>
GCM_DEMO_PASSWORD=<mot de passe commun des comptes de démonstration, ex. Test-Masae-2026!>
GCM_ADMIN_PASSWORD=
GCM_SEED=true
GCM_HTTP_PORT=80
```

**Mode « pré-production »** : comme en production, aucun compte de démonstration ; seul le compte `admin` est créé et l'administrateur crée ensuite les comptes nominatifs. Contenu du fichier `.env` :

```ini
COMPOSE_PROJECT_NAME=gcm
POSTGRES_DB=gcm
POSTGRES_USER=gcm
POSTGRES_PASSWORD=<première valeur générée>
GCM_JWT_SECRET=<deuxième valeur générée>
GCM_DEMO_PASSWORD=
GCM_ADMIN_PASSWORD=<mot de passe initial de l'admin, 12 caractères minimum>
GCM_SEED=true
GCM_HTTP_BIND=0.0.0.0
GCM_HTTP_PORT=80
```

Explications :

| Variable | Rôle |
|---|---|
| `COMPOSE_PROJECT_NAME` | Nom de l'installation. Les volumes s'appellent alors `gcm_pgdata` et `gcm_ged`. **Ne plus le modifier** après le premier démarrage, sinon la plateforme repart d'une base vide. |
| `POSTGRES_PASSWORD` | Mot de passe de la base (12 caractères minimum en pré-production). |
| `GCM_JWT_SECRET` | Clé de signature des sessions de connexion (48 octets minimum en pré-production). La changer déconnecte tout le monde. |
| `GCM_DEMO_PASSWORD` | Mode test uniquement : mot de passe des comptes de démonstration. Vide = aucun compte de démonstration. |
| `GCM_ADMIN_PASSWORD` | Pré-production : mot de passe initial du compte `admin`, à retirer du fichier après la première connexion. |
| `GCM_SEED` | Import automatique des référentiels (26 structures, acteurs, nomenclature, seuils) au premier démarrage, depuis le classeur fourni avec la plateforme. |
| `GCM_HTTP_BIND` | Pré-production : `0.0.0.0` rend la plateforme accessible depuis les autres postes. |
| `GCM_HTTP_PORT` | Port de l'interface : `80` (adresse sans numéro de port) ou `8080` si le port 80 est déjà pris (voir A.9.1). |

Enregistrez et fermez le Bloc-notes. Vérifiez que le fichier s'appelle bien `.env` :

```powershell
Get-ChildItem -Force C:\GCM\stock\.env
```

## A.9 Démarrer la plateforme

### A.9.1 Vérifier que le port est libre

```powershell
netstat -ano | findstr ":80 "
```

Si une ligne `LISTENING` apparaît sur `0.0.0.0:80`, le port 80 est déjà utilisé (souvent par IIS ou un autre logiciel). Mettez alors `GCM_HTTP_PORT=8080` dans `.env` ; l'adresse de la plateforme sera `http://192.168.1.50:8080`.

### A.9.2 Premier démarrage

Docker Desktop doit être lancé (icône de baleine dans la barre des tâches, état « Engine running »).

**Mode test** :

```powershell
cd C:\GCM\stock
docker compose up -d --build
```

**Mode pré-production** :

```powershell
cd C:\GCM\stock
docker compose -f docker-compose.yml -f docker-compose.prod.yml up -d --build
```

Le premier démarrage dure de 10 à 30 minutes selon la connexion : Docker télécharge les images et compile la plateforme. Les démarrages suivants prennent moins d'une minute.

### A.9.3 Suivre le démarrage

```powershell
docker compose ps
docker compose logs -f api
```

Attendez les lignes :

- `Seed GCM : 26 structures, … comptes, … acteurs importés …` (premier démarrage seulement) ;
- `Started GcmApplication in … seconds`.

Quittez l'affichage des journaux avec **Ctrl + C** (cela n'arrête pas la plateforme). `docker compose ps` doit montrer `db` « healthy », `api` et `web` « Up ».

En mode pré-production, si l'API s'arrête aussitôt avec « Configuration de production refusée », le message indique la valeur à corriger dans `.env` (secret trop court, mot de passe de démonstration renseigné…). Corrigez puis relancez la commande de démarrage.

> En mode pré-production, ajoutez `-f docker-compose.yml -f docker-compose.prod.yml` après `docker compose` dans **toutes** les commandes de ce manuel (`ps`, `logs`, `stop`, `exec`…).

## A.10 Ouvrir l'accès aux autres postes

### A.10.1 Pare-feu Windows

Dans PowerShell **en administrateur** (remplacez 80 par 8080 si vous avez changé le port) :

```powershell
New-NetFirewallRule -DisplayName "GCM MASAE - interface web" -Direction Inbound -Protocol TCP -LocalPort 80 -Action Allow -Profile Domain,Private
```

Si un antivirus ou pare-feu tiers est installé (Kaspersky, ESET, etc.), créez-y la même autorisation, ou demandez-le à l'administrateur.

### A.10.2 Tester

1. Sur l'ordinateur hôte, ouvrez <http://localhost> (ou `http://localhost:8080`) : la page de connexion s'affiche.
2. Sur un autre poste du réseau, ouvrez `http://192.168.1.50` (ou `http://192.168.1.50:8080`).
3. Si la page ne s'ouvre pas, testez la connexion depuis l'autre poste, dans PowerShell :
   ```powershell
   Test-NetConnection 192.168.1.50 -Port 80
   ```
   `TcpTestSucceeded : False` indique un blocage réseau : pare-feu (A.10.1), profil « Public » (A.4), réseau Wi-Fi invité isolé ou filtrage entre sous-réseaux (voir l'administrateur réseau).

### A.10.3 Première connexion

**Mode test** : comptes créés avec le mot de passe `GCM_DEMO_PASSWORD` :

| Identifiant | Rôle | Service |
|---|---|---|
| `admin` | Administrateur fonctionnel | DAGE (STR-001) |
| `ordonnateur` | Ordonnateur principal | DAGE |
| `ordonnateur.delegue` | Ordonnateur délégué, président de la commission de la DAGE | DAGE |
| `comptable` | Comptable principal des matières | DAGE |
| `comptable.bfpa` | Comptable secondaire | BFPA |
| `comptable.ordre` | Comptable d'ordre | DAGE |
| `magasinier` | Magasinier-fichiste | DAGE |
| `controle` | Contrôle CBM / CRF, consultation seule | DAGE |

L'administrateur peut créer d'autres comptes pour les agents (**Référentiels › Utilisateurs**).

**Mode pré-production** : connectez-vous avec `admin` et `GCM_ADMIN_PASSWORD`, changez le mot de passe, créez les comptes nominatifs, puis retirez la valeur de `GCM_ADMIN_PASSWORD` du fichier `.env`.

Communiquez ensuite aux agents l'adresse `http://192.168.1.50`, leur identifiant et leur mot de passe. Navigateurs conseillés : Chrome, Edge ou Firefox récents.

> **Sécurité du réseau local** : l'accès par `http://` n'est pas chiffré. Une personne capable d'observer le trafic du réseau peut lire les mots de passe et les jetons de session. Réservez donc cette installation aux tests, sur le réseau interne du ministère, avec des données fictives. Donnez aux agents des mots de passe de test qui ne servent nulle part ailleurs, et ne réutilisez jamais ces mots de passe en production (partie B, accessible uniquement en HTTPS).

### A.10.4 Séance de test à plusieurs : limite des connexions

Pour se protéger des essais de mots de passe, l'interface accepte au plus 10 tentatives de connexion par minute (avec 5 d'avance) **par adresse IP**. Sous Docker Desktop, toutes les connexions des agents arrivent avec la même adresse interne. Si plus de 5 agents se connectent dans la même minute, certains reçoivent une erreur 429 « Too Many Requests » et doivent réessayer une minute plus tard.

Pour une séance de formation avec beaucoup d'agents, relâchez la limite avant le démarrage :

1. Ouvrez `C:\GCM\stock\frontend\nginx.conf` avec le Bloc-notes.
2. Sur la première ligne, remplacez `rate=10r/m` par `rate=120r/m`.
3. Sur la ligne `limit_req zone=gcm_login burst=5 nodelay;`, remplacez `burst=5` par `burst=50`.
4. Enregistrez puis reconstruisez l'interface : `docker compose up -d --build web`.

Cette modification locale sera à reporter après chaque mise à jour (A.11.3) ; `git stash` puis `git stash pop` la mettent de côté pendant le `git pull`.

## A.11 Exploitation au quotidien

### A.11.1 Démarrage et arrêt

| Action | Commande (dans `C:\GCM\stock`) |
|---|---|
| État des conteneurs | `docker compose ps` |
| Arrêter la plateforme | `docker compose stop` |
| Redémarrer la plateforme | `docker compose start` |
| Redémarrer seulement l'API | `docker compose restart api` |
| Journaux de l'API (100 dernières lignes) | `docker compose logs --tail 100 api` |
| Espace disque utilisé par Docker | `docker system df` |

Après un redémarrage de Windows, Docker Desktop se lance à l'ouverture de la session et relance automatiquement les conteneurs. **Une session Windows doit donc être ouverte** sur l'ordinateur hôte. Pour qu'elle s'ouvre seule après une coupure de courant, l'administrateur peut configurer l'ouverture de session automatique (`netplwiz`), puis verrouiller l'écran (Windows + L).

### A.11.2 Sauvegardes

Créez le fichier `C:\GCM\sauvegarde.ps1` avec le contenu suivant :

```powershell
# Sauvegarde de la base et de la GED de la plateforme GCM (installation Docker Desktop)
param([string]$Dest = "C:\GCM\sauvegardes", [int]$Jours = 30)
$ErrorActionPreference = "Stop"
function Verifier($etape) { if ($LASTEXITCODE -ne 0) { throw "Échec : $etape" } }

Set-Location "C:\GCM\stock"
New-Item -ItemType Directory -Force -Path $Dest | Out-Null
$horo = Get-Date -Format "yyyyMMdd-HHmmss"
$db  = (docker compose ps -q db).Trim();  Verifier "conteneur db"
$api = (docker compose ps -q api).Trim(); Verifier "conteneur api"

docker exec $db sh -c 'pg_dump -U $POSTGRES_USER -d $POSTGRES_DB -Fc -f /tmp/gcm.dump'; Verifier "pg_dump"
docker cp "${db}:/tmp/gcm.dump" "$Dest\gcm-base-$horo.dump"; Verifier "copie de la base"
docker exec $db rm -f /tmp/gcm.dump

docker exec $api tar -C /data -czf /tmp/gcm-ged.tar.gz ged; Verifier "archive GED"
docker cp "${api}:/tmp/gcm-ged.tar.gz" "$Dest\gcm-ged-$horo.tar.gz"; Verifier "copie de la GED"
docker exec $api rm -f /tmp/gcm-ged.tar.gz

Get-ChildItem $Dest -Filter "gcm-*" | Where-Object { $_.LastWriteTime -lt (Get-Date).AddDays(-$Jours) } | Remove-Item
Write-Output "Sauvegarde terminée : $Dest\gcm-base-$horo.dump et $Dest\gcm-ged-$horo.tar.gz"
```

En mode pré-production, remplacez les deux lignes `docker compose ps -q …` par `docker compose -f docker-compose.yml -f docker-compose.prod.yml ps -q …`.

Testez-le :

```powershell
powershell -ExecutionPolicy Bypass -File C:\GCM\sauvegarde.ps1
```

Planifiez-le chaque jour à 13 h, heure où l'ordinateur est allumé (PowerShell en administrateur, en indiquant le compte Windows qui ouvre la session sur l'ordinateur hôte) :

```powershell
schtasks /Create /SC DAILY /ST 13:00 /TN "GCM MASAE sauvegarde" /RU "NOM_DU_COMPTE" /IT /TR "powershell -ExecutionPolicy Bypass -File C:\GCM\sauvegarde.ps1"
```

Copiez régulièrement le dossier `C:\GCM\sauvegardes` sur un disque externe ou un partage réseau : une sauvegarde laissée sur le même disque est perdue avec lui.

**Restauration** (remplace toutes les données actuelles par celles de la sauvegarde). La sauvegarde est d'abord restaurée dans une base temporaire `gcm_restaure` ; la base actuelle n'est supprimée que si cette restauration a réussi. De même, l'archive de la GED est d'abord décompressée à part :

```powershell
cd C:\GCM\stock
docker compose stop api web
$db = (docker compose ps -q db).Trim()
docker cp "C:\GCM\sauvegardes\gcm-base-AAAAMMJJ-HHMMSS.dump" "${db}:/tmp/restaure.dump"
docker exec $db sh -c 'set -e; U=$POSTGRES_USER; B=$POSTGRES_DB; dropdb -U $U --if-exists gcm_restaure; createdb -U $U gcm_restaure; pg_restore -U $U -d gcm_restaure --exit-on-error /tmp/restaure.dump; dropdb -U $U $B; echo ALTER DATABASE gcm_restaure RENAME TO $B | psql -U $U -d postgres; rm /tmp/restaure.dump; echo BASE RESTAUREE'
```

Ne continuez que si le message `BASE RESTAUREE` s'affiche. En cas d'erreur, la base actuelle est intacte : relancez simplement `docker compose start api web`.

```powershell
docker compose start api
$api = (docker compose ps -q api).Trim()
docker cp "C:\GCM\sauvegardes\gcm-ged-AAAAMMJJ-HHMMSS.tar.gz" "${api}:/tmp/ged.tar.gz"
docker exec $api sh -c 'set -e; rm -rf /tmp/ged-restaure; mkdir /tmp/ged-restaure; tar -C /tmp/ged-restaure -xzf /tmp/ged.tar.gz; test -d /tmp/ged-restaure/ged; find /data/ged -mindepth 1 -delete; cp -a /tmp/ged-restaure/ged/. /data/ged/; rm -rf /tmp/ged-restaure /tmp/ged.tar.gz; echo GED RESTAUREE'
docker compose start web
```

### A.11.3 Mettre à jour la plateforme

Quand une nouvelle version est publiée sur la branche `main` :

```powershell
powershell -ExecutionPolicy Bypass -File C:\GCM\sauvegarde.ps1
cd C:\GCM\stock
git pull
docker compose up -d --build
docker compose logs -f api
```

Les évolutions de la base s'appliquent automatiquement au démarrage de l'API (migrations Liquibase). Demandez ensuite aux agents de recharger la page avec **Ctrl + F5**.

## A.12 Annexe : Docker Engine sous WSL, sans Docker Desktop

Cette variante gratuite remplace les étapes A.6.2 et A.10.1.

1. Installez Ubuntu dans WSL (PowerShell en administrateur), puis créez l'utilisateur Linux demandé :
   ```powershell
   wsl --install -d Ubuntu-24.04
   ```
2. Dans Ubuntu, installez Docker Engine avec les commandes de la section B.4 (identiques), puis activez systemd. Ajoutez dans `/etc/wsl.conf` :
   ```ini
   [boot]
   systemd=true
   ```
   puis, dans PowerShell : `wsl --shutdown`, et rouvrez Ubuntu.
3. Clonez et configurez la plateforme **dans Ubuntu** (ex. `~/gcm`), comme en B.5 et B.6, en mode test ou pré-production.
4. Rendez la plateforme accessible depuis le réseau. Dans `C:\Users\<compte>\.wslconfig`, ajoutez :
   ```ini
   [wsl2]
   networkingMode=mirrored
   ```
   puis `wsl --shutdown`. Le mode « mirrored » nécessite Windows 11 22H2 ou plus récent. Créez ensuite la règle de pare-feu Windows de A.10.1 et, en administrateur :
   ```powershell
   Set-NetFirewallHyperVVMSetting -Name '{40E0AC32-46A5-438A-A0B2-2B479E8F2E90}' -DefaultInboundAction Allow
   ```
5. Pour que la plateforme démarre avec Windows et reste en service, Ubuntu doit garder un processus actif : sinon WSL s'arrête après quelques secondes d'inactivité, Docker compris. Créez cette tâche planifiée (PowerShell en administrateur, session du compte qui ouvre Windows sur l'ordinateur hôte) :
   ```powershell
   $action = New-ScheduledTaskAction -Execute "powershell.exe" -Argument "-WindowStyle Hidden -Command wsl.exe -d Ubuntu-24.04 --exec sleep infinity"
   $declencheur = New-ScheduledTaskTrigger -AtLogOn -User $env:USERNAME
   $reglages = New-ScheduledTaskSettingsSet -ExecutionTimeLimit ([TimeSpan]::Zero) -AllowStartIfOnBatteries -DontStopIfGoingOnBatteries
   Register-ScheduledTask -TaskName "GCM MASAE - WSL" -Action $action -Trigger $declencheur -Settings $reglages
   Start-ScheduledTask -TaskName "GCM MASAE - WSL"
   ```
   Vérifiez avec `wsl -l -v` : Ubuntu-24.04 doit rester à l'état `Running`. Comme pour Docker Desktop, une session Windows doit rester ouverte sur l'ordinateur hôte (verrouillée si besoin).

---

# Partie B — Hébergement web chez SENUM

## B.1 Ce qu'il faut demander à SENUM

Adressez à SENUM une demande de machine virtuelle avec les éléments suivants :

| Élément | Demande |
|---|---|
| Système | Ubuntu Server 24.04 LTS, 64 bits |
| Processeur / mémoire | 4 vCPU et 8 Go de RAM (minimum : 2 vCPU et 4 Go) |
| Disques | 40 Go pour le système + un second disque de 100 Go pour les données Docker et les sauvegardes, extensible |
| Adresse | Une adresse IP publique, ou la publication par le reverse proxy / pare-feu applicatif de SENUM |
| Nom de domaine | Un enregistrement DNS, ex. `gcm.agriculture.gouv.sn`, pointant vers cette adresse |
| Flux entrants | TCP 443 (HTTPS) et 80 (redirection et validation du certificat) depuis Internet ; TCP 22 (SSH) **uniquement** depuis les adresses des administrateurs ou un VPN |
| Flux sortants | Accès Internet pendant l'installation et les mises à jour : `download.docker.com`, `registry-1.docker.io` et `production.cloudflare.docker.com` (images Docker), `repo.maven.apache.org` (bibliothèques Java), `registry.npmjs.org` (bibliothèques de l'interface), `github.com` (code), miroirs Ubuntu, `acme-v02.api.letsencrypt.org` (certificat). Si ces flux sont interdits, suivez B.11 (installation hors ligne). |
| Certificat | Soit Let's Encrypt (gratuit, renouvelé automatiquement, nécessite le port 80 ouvert), soit un certificat fourni par SENUM ou l'autorité de certification de l'État |
| Accès | Un compte administrateur (sudo) par clé SSH |
| Sauvegarde | Les instantanés (snapshots) proposés par SENUM, en plus des sauvegardes décrites en B.9 |

Dans la suite, le serveur est noté `gcm.agriculture.gouv.sn` et l'administrateur Linux `admingcm` : remplacez-les par vos valeurs.

## B.2 Se connecter au serveur

Depuis un poste Windows, le client SSH est intégré à PowerShell.

1. Créez une paire de clés (une fois par administrateur) :
   ```powershell
   ssh-keygen -t ed25519 -C "admin GCM"
   ```
   Acceptez l'emplacement proposé et choisissez une phrase de passe.
2. Transmettez à SENUM la **clé publique** `C:\Users\<compte>\.ssh\id_ed25519.pub`, jamais la clé privée.
3. Connectez-vous :
   ```powershell
   ssh admingcm@gcm.agriculture.gouv.sn
   ```

Toutes les commandes suivantes sont à taper sur le serveur.

## B.3 Préparer le serveur

### B.3.1 Mises à jour et fuseau horaire

```bash
sudo apt update && sudo apt full-upgrade -y
sudo timedatectl set-timezone Africa/Dakar
sudo apt install -y git curl ca-certificates ufw fail2ban unattended-upgrades
sudo dpkg-reconfigure -plow unattended-upgrades    # répondre « Oui » : mises à jour de sécurité automatiques
sudo reboot
```

### B.3.2 Durcir SSH

Vérifiez d'abord que la connexion par clé fonctionne, puis interdisez les mots de passe et la connexion directe de `root` :

```bash
sudo tee /etc/ssh/sshd_config.d/90-gcm.conf <<'EOF'
PasswordAuthentication no
PermitRootLogin no
EOF
sudo systemctl restart ssh
```

Gardez la session ouverte et testez une nouvelle connexion dans une autre fenêtre avant de fermer la première.

`fail2ban` bloque automatiquement les adresses qui multiplient les échecs de connexion SSH (configuration par défaut active).

### B.3.3 Pare-feu

```bash
sudo ufw default deny incoming
sudo ufw default allow outgoing
sudo ufw allow OpenSSH
sudo ufw allow 80/tcp
sudo ufw allow 443/tcp
sudo ufw enable
sudo ufw status verbose
```

> Docker contourne `ufw` pour les ports qu'il publie. C'est pourquoi, en production, l'interface n'est publiée que sur `127.0.0.1:8081` (voir B.6) et seul nginx (B.7) est exposé.

### B.3.4 Monter le disque de données

Le second disque accueille les données Docker (`/var/lib/docker`) et les sauvegardes. À faire **avant** d'installer Docker.

```bash
lsblk                                   # repérer le second disque, ex. /dev/sdb, sans partition
sudo mkfs.ext4 -L gcmdata /dev/sdb      # ATTENTION : efface le disque indiqué
sudo mkdir -p /srv/gcmdata
echo 'LABEL=gcmdata /srv/gcmdata ext4 defaults,noatime 0 2' | sudo tee -a /etc/fstab
sudo mount -a && df -h /srv/gcmdata
sudo mkdir -p /srv/gcmdata/docker /srv/gcmdata/sauvegardes
sudo chown "$USER": /srv/gcmdata/sauvegardes   # le compte de déploiement écrit les sauvegardes et leur journal
sudo mkdir -p /etc/docker
echo '{ "data-root": "/srv/gcmdata/docker", "log-driver": "json-file", "log-opts": { "max-size": "20m", "max-file": "5" } }' | sudo tee /etc/docker/daemon.json
```

## B.4 Installer Docker Engine

Installation depuis le dépôt officiel de Docker :

```bash
sudo install -m 0755 -d /etc/apt/keyrings
sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
sudo chmod a+r /etc/apt/keyrings/docker.asc
echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "${UBUNTU_CODENAME:-$VERSION_CODENAME}") stable" | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
sudo apt update
sudo apt install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
sudo systemctl enable --now docker
sudo usermod -aG docker $USER
```

Déconnectez-vous puis reconnectez-vous (pour l'appartenance au groupe `docker`), et vérifiez :

```bash
docker version
docker compose version
docker info | grep "Docker Root Dir"     # doit afficher /srv/gcmdata/docker
docker run --rm hello-world
```

## B.5 Récupérer la plateforme

```bash
sudo mkdir -p /opt/gcm && sudo chown $USER: /opt/gcm
git clone https://github.com/malickBop/stock.git /opt/gcm
cd /opt/gcm
git log -1 --oneline
```

## B.6 Configurer et démarrer en production

### B.6.1 Fichier `.env`

```bash
cd /opt/gcm
cp .env.example .env
chmod 600 .env
echo "POSTGRES_PASSWORD=$(openssl rand -base64 24)"
echo "GCM_JWT_SECRET=$(openssl rand -base64 48)"
nano .env
```

Contenu à obtenir (reportez les deux valeurs affichées) :

```ini
COMPOSE_PROJECT_NAME=gcm
POSTGRES_DB=gcm
POSTGRES_USER=gcm
POSTGRES_PASSWORD=<valeur générée>
GCM_JWT_SECRET=<valeur générée>
GCM_DEMO_PASSWORD=
GCM_ADMIN_PASSWORD=<mot de passe initial de l'admin, 12 caractères minimum>
GCM_SEED=true
GCM_HTTP_BIND=127.0.0.1
GCM_HTTP_PORT=8081
GCM_SWAGGER=false
```

Enregistrez avec Ctrl + O, Entrée, puis quittez avec Ctrl + X. Conservez une copie de `POSTGRES_PASSWORD` et `GCM_JWT_SECRET` dans le coffre-fort de mots de passe de la DSI.

### B.6.2 Démarrage

Pour éviter de répéter les deux fichiers de configuration, créez un alias :

```bash
echo "alias gcm='docker compose -f /opt/gcm/docker-compose.yml -f /opt/gcm/docker-compose.prod.yml --project-directory /opt/gcm'" >> ~/.bashrc
source ~/.bashrc
```

Puis :

```bash
cd /opt/gcm
gcm up -d --build
gcm logs -f api
```

Attendez `Compte administrateur initial créé`, `Seed GCM : 26 structures…` et `Started GcmApplication`, puis Ctrl + C. Vérifiez :

```bash
gcm ps
curl -sI http://127.0.0.1:8081 | head -1      # HTTP/1.1 200 OK
```

Le profil de production refuse de démarrer (« Configuration de production refusée ») si le secret JWT fait moins de 48 octets, si le mot de passe de la base fait moins de 12 caractères, ou si `GCM_DEMO_PASSWORD` est renseigné. Le message indique la valeur à corriger.

## B.7 Publier en HTTPS avec nginx

### B.7.1 Cas 1 : le serveur reçoit directement le trafic Internet

Installez nginx et certbot :

```bash
sudo apt install -y nginx certbot python3-certbot-nginx
```

Créez le site :

```bash
sudo tee /etc/nginx/sites-available/gcm <<'EOF'
server {
    listen 80;
    listen [::]:80;
    server_name gcm.agriculture.gouv.sn;

    client_max_body_size 25m;

    location / {
        proxy_pass http://127.0.0.1:8081;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto $scheme;
        proxy_read_timeout 120s;
    }
}
EOF
sudo ln -s /etc/nginx/sites-available/gcm /etc/nginx/sites-enabled/gcm
sudo rm -f /etc/nginx/sites-enabled/default
sudo nginx -t && sudo systemctl reload nginx
```

Obtenez le certificat Let's Encrypt. certbot ajoute HTTPS et la redirection depuis HTTP :

```bash
sudo certbot --nginx -d gcm.agriculture.gouv.sn --redirect -m dsi@agriculture.gouv.sn --agree-tos
sudo certbot renew --dry-run       # vérifie le renouvellement automatique (tâche systemd installée par certbot)
```

Ajoutez l'en-tête HSTS dans le bloc `server { listen 443 ssl; … }` créé par certbot dans `/etc/nginx/sites-available/gcm` :

```nginx
    add_header Strict-Transport-Security "max-age=31536000" always;
```

puis `sudo nginx -t && sudo systemctl reload nginx`.

**Avec un certificat fourni par SENUM** à la place de Let's Encrypt : copiez le certificat complet (certificat + chaîne) et la clé privée dans `/etc/ssl/gcm/`, puis remplacez le contenu du site par :

```nginx
server {
    listen 80;
    server_name gcm.agriculture.gouv.sn;
    return 301 https://$host$request_uri;
}
server {
    listen 443 ssl http2;
    server_name gcm.agriculture.gouv.sn;
    ssl_certificate     /etc/ssl/gcm/fullchain.pem;
    ssl_certificate_key /etc/ssl/gcm/privkey.pem;
    ssl_protocols TLSv1.2 TLSv1.3;
    add_header Strict-Transport-Security "max-age=31536000" always;
    client_max_body_size 25m;

    location / {
        proxy_pass http://127.0.0.1:8081;
        proxy_set_header Host $host;
        proxy_set_header X-Real-IP $remote_addr;
        proxy_set_header X-Forwarded-For $proxy_add_x_forwarded_for;
        proxy_set_header X-Forwarded-Proto https;
        proxy_read_timeout 120s;
    }
}
```

```bash
sudo chmod 600 /etc/ssl/gcm/privkey.pem
sudo nginx -t && sudo systemctl reload nginx
```

### B.7.2 Cas 2 : SENUM publie le site par son propre reverse proxy

Si le reverse proxy ou pare-feu applicatif de SENUM termine le HTTPS et transmet le trafic à la machine virtuelle sur son adresse privée :

1. Dans `.env`, publiez l'interface sur l'adresse privée de la VM : `GCM_HTTP_BIND=<adresse privée de la VM>` et `GCM_HTTP_PORT=8081`, puis `gcm up -d`.
2. Demandez à SENUM de diriger `https://gcm.agriculture.gouv.sn` vers `http://<adresse privée>:8081`, en transmettant les en-têtes `Host`, `X-Forwarded-For` et `X-Forwarded-Proto`, avec une taille de requête de 25 Mo minimum et un délai de réponse de 120 secondes.
3. Comme Docker contourne `ufw`, demandez à SENUM de n'autoriser le port 8081 que depuis son reverse proxy (pare-feu réseau du centre de données).

### B.7.3 Limite des tentatives de connexion derrière un reverse proxy

Derrière un reverse proxy, l'interface voit toutes les connexions avec l'adresse du proxy. La limite de 10 tentatives de connexion par minute (voir A.10.4) s'applique alors à l'ensemble des agents, au lieu de chaque poste. Pour retrouver l'adresse réelle de chaque agent, ajoutez au début du bloc `server {` de `/opt/gcm/frontend/nginx.conf` :

```nginx
  set_real_ip_from 10.0.0.0/8;
  set_real_ip_from 172.16.0.0/12;
  set_real_ip_from 192.168.0.0/16;
  real_ip_header X-Forwarded-For;
  real_ip_recursive on;
```

puis reconstruisez l'interface : `gcm up -d --build web`. Dans le cas 2, ajoutez aussi l'adresse du reverse proxy de SENUM si elle n'est pas dans ces plages.

## B.8 Mise en service

1. Ouvrez `https://gcm.agriculture.gouv.sn` et connectez-vous avec `admin` et `GCM_ADMIN_PASSWORD`.
2. Changez immédiatement le mot de passe de `admin`.
3. Vérifiez les référentiels importés (**Référentiels** : structures, acteurs, nomenclature, seuils et exercice en cours).
4. Créez les comptes nominatifs des agents (**Référentiels › Utilisateurs**), rattachez-les à leur acteur et constituez les commissions de réception.
5. Retirez le mot de passe initial de `.env` (laissez `GCM_ADMIN_PASSWORD=` vide), puis appliquez : `gcm up -d`.
6. Si des partenaires (SIGIF, SYSBUDGEP) doivent consulter l'API d'interopérabilité, créez une clé par partenaire (Guide d'administration, § 5) et passez `GCM_SWAGGER=true` seulement s'ils ont besoin de la documentation en ligne de l'API.
7. Faites une première sauvegarde (B.9) et un essai de restauration sur une autre machine.

Les données saisies pendant les tests sur le réseau local (partie A) ne sont **pas** reprises : la production démarre avec une base propre. Les états antérieurs (fichiers Excel) s'importent ensuite par **États › Reprise des états antérieurs**.

## B.9 Sauvegardes

Le script `outils/sauvegarde.sh` sauvegarde la base et la GED, avec rotation.

```bash
cd /opt/gcm
outils/sauvegarde.sh /srv/gcmdata/sauvegardes 30      # test manuel
ls -lh /srv/gcmdata/sauvegardes
```

Planification quotidienne à 2 h :

```bash
crontab -e
```

Ajoutez la ligne :

```cron
0 2 * * * cd /opt/gcm && outils/sauvegarde.sh /srv/gcmdata/sauvegardes 30 >> /srv/gcmdata/sauvegardes/sauvegarde.log 2>&1
```

**Copie hors du serveur** (obligatoire) : chaque nuit, copiez le dossier vers un autre serveur ou le service de sauvegarde de SENUM, par exemple :

```cron
30 3 * * * rsync -a --delete /srv/gcmdata/sauvegardes/ sauvegarde@serveur-sauvegarde:/sauvegardes/gcm/
```

(après avoir installé la clé SSH du compte `admingcm` sur `serveur-sauvegarde`).

**Restauration** (remplace toutes les données actuelles). Comme en A.11.2, la base actuelle n'est supprimée qu'après la restauration réussie de la sauvegarde dans une base temporaire, et l'archive de la GED est décompressée à part avant de remplacer les fichiers :

```bash
cd /opt/gcm
gcm stop api web
gcm cp /srv/gcmdata/sauvegardes/gcm-base-AAAAMMJJ-HHMMSS.dump db:/tmp/restaure.dump
gcm exec db sh -c 'set -e; U=$POSTGRES_USER; B=$POSTGRES_DB; dropdb -U $U --if-exists gcm_restaure; createdb -U $U gcm_restaure; pg_restore -U $U -d gcm_restaure --exit-on-error /tmp/restaure.dump; dropdb -U $U $B; echo ALTER DATABASE gcm_restaure RENAME TO $B | psql -U $U -d postgres; rm /tmp/restaure.dump; echo BASE RESTAUREE'
```

Ne continuez que si `BASE RESTAUREE` s'affiche ; sinon la base actuelle est intacte et `gcm start api web` remet la plateforme en service.

```bash
gcm start api
gcm cp /srv/gcmdata/sauvegardes/gcm-ged-AAAAMMJJ-HHMMSS.tar.gz api:/tmp/ged.tar.gz
gcm exec api sh -c 'set -e; rm -rf /tmp/ged-restaure; mkdir /tmp/ged-restaure; tar -C /tmp/ged-restaure -xzf /tmp/ged.tar.gz; test -d /tmp/ged-restaure/ged; find /data/ged -mindepth 1 -delete; cp -a /tmp/ged-restaure/ged/. /data/ged/; rm -rf /tmp/ged-restaure /tmp/ged.tar.gz; echo GED RESTAUREE'
gcm start web
```

## B.10 Exploitation et maintenance

| Action | Commande |
|---|---|
| État des conteneurs | `gcm ps` |
| Journaux de l'API | `gcm logs --tail 200 api` |
| Journaux nginx | `sudo tail -f /var/log/nginx/access.log /var/log/nginx/error.log` |
| Redémarrer l'API | `gcm restart api` |
| Arrêter / démarrer | `gcm stop` / `gcm start` |
| Espace disque | `df -h /srv/gcmdata` et `docker system df` |
| Nettoyer les anciennes images après mise à jour | `docker image prune -f` |

**Mise à jour de la plateforme** :

```bash
cd /opt/gcm
outils/sauvegarde.sh /srv/gcmdata/sauvegardes 30
git pull
gcm up -d --build
gcm logs -f api
```

Les migrations de la base s'appliquent automatiquement. Si vous avez modifié `frontend/nginx.conf` (B.7.3), faites `git stash` avant `git pull` et `git stash pop` après.

**Mises à jour du système** : les correctifs de sécurité s'installent automatiquement. Une fois par mois, faites `sudo apt update && sudo apt full-upgrade -y`, puis `sudo reboot` si le fichier `/var/run/reboot-required` existe. Les conteneurs redémarrent seuls avec le serveur.

**Surveillance** : demandez à SENUM, ou configurez un service de supervision, pour tester toutes les 5 minutes que `https://gcm.agriculture.gouv.sn` répond. Surveillez aussi l'espace disque et l'expiration du certificat.

## B.11 Installation sans accès Internet sur le serveur

Si SENUM n'autorise pas les flux sortants vers Docker Hub, Maven Central et npm, construisez les images sur une machine connectée (par exemple l'ordinateur Windows de la partie A), puis transférez-les.

Sur la machine connectée, avec le même `COMPOSE_PROJECT_NAME=gcm` dans `.env` :

```powershell
cd C:\GCM\stock
git pull
docker compose -f docker-compose.yml -f docker-compose.prod.yml build
docker pull postgres:16-alpine
docker save -o C:\GCM\gcm-images.tar gcm-api gcm-web postgres:16-alpine
scp C:\GCM\gcm-images.tar admingcm@gcm.agriculture.gouv.sn:
```

Sur le serveur (le code peut aussi être copié par `scp` si GitHub n'est pas joignable) :

```bash
docker load -i ~/gcm-images.tar && rm ~/gcm-images.tar
cd /opt/gcm
gcm up -d --no-build
```

Docker Engine, nginx et certbot s'installent depuis les miroirs Ubuntu et Docker ; si eux aussi sont inaccessibles, demandez à SENUM leur miroir interne. Sans accès à Let's Encrypt, utilisez un certificat fourni par SENUM (B.7.1).

## B.12 Dépannage

| Symptôme | Cause probable et solution |
|---|---|
| `api` redémarre en boucle | `gcm logs api` : base injoignable, « Configuration de production refusée » (corriger `.env`), disque plein |
| Page blanche ou ancienne interface après mise à jour | Recharger avec Ctrl + F5 ; vérifier que `--build` a bien été utilisé |
| 502 Bad Gateway | Conteneur `web` arrêté (`gcm ps`) ou mauvais port dans la configuration nginx |
| 413 Request Entity Too Large à l'import d'un scan | `client_max_body_size 25m;` manquant dans nginx ou dans le reverse proxy de SENUM |
| 429 Too Many Requests à la connexion | Limite des tentatives de connexion : voir A.10.4 ou B.7.3 |
| Tous les utilisateurs déconnectés | `GCM_JWT_SECRET` modifié ou session expirée (4 h en production) : se reconnecter |
| Plateforme vide après une manipulation | `COMPOSE_PROJECT_NAME` modifié ou dossier renommé : remettre la valeur d'origine ; les volumes `gcm_pgdata` et `gcm_ged` sont toujours là (`docker volume ls`) |
| Certificat expiré | `sudo certbot renew` puis `sudo systemctl reload nginx` |

---

# Récapitulatif

| Étape | Réseau local (Windows) | Web (SENUM) |
|---|---|---|
| Système | Windows 10 22H2 / 11, 16 Go de RAM | Ubuntu Server 24.04 LTS, 4 vCPU, 8 Go |
| Logiciels | WSL 2, Docker Desktop, Git | Docker Engine, Git, nginx, certbot, ufw, fail2ban |
| Configuration | `.env` en mode test ou pré-production | `.env` de production |
| Démarrage | `docker compose up -d --build` | `gcm up -d --build` (surcharge de production) |
| Accès | `http://192.168.1.50`, pare-feu Windows ouvert | `https://gcm.agriculture.gouv.sn`, HTTPS par nginx |
| Sauvegarde | `sauvegarde.ps1` + Planificateur de tâches + copie externe | `outils/sauvegarde.sh` + cron + copie hors serveur |
| Mise à jour | `git pull` puis `docker compose up -d --build` | `git pull` puis `gcm up -d --build` |
