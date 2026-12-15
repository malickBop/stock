# Manuel d'installation — Plateforme GCM sur le serveur physique du MASAE hébergé chez SENUM

Ce manuel décrit, commande par commande, l'installation de la plateforme de comptabilité des matières (GCM) sur le serveur physique du ministère hébergé chez SENUM. Ce serveur sert déjà le site `siagriculture.gouv.sn`.

| Caractéristique du serveur | Valeur relevée |
|---|---|
| Modèle | HP Z840 Workstation |
| Système | Ubuntu 14.04.6 LTS, noyau 3.16 |
| Processeur | 16 cœurs, virtualisation matérielle Intel VT-x |
| Mémoire | 15 Go, dont environ 11 Go disponibles |
| Disque | `/dev/sda2`, 901 Go, dont 816 Go libres |
| Serveur web | Apache 2.4.37, ports 80 et 443 (site `siagriculture.gouv.sn`) |
| Accès | PuTTY (SSH), compte `maer` avec droits `sudo` |
| Certificat HTTPS | Fourni par SENUM, installé par le ministère |

---

## 1. Principe retenu

### 1.1 Pourquoi une machine virtuelle

La plateforme n'est **pas** installée directement sur Ubuntu 14.04 :

- La dernière version de Docker disponible pour Ubuntu 14.04 est la 18.06 (2018). Elle ne fait pas fonctionner les images actuelles de la plateforme (PostgreSQL 16, Java 17, nginx).
- Sans Docker, Ubuntu 14.04 ne propose que PostgreSQL 11 au maximum, et l'installation modifierait des bibliothèques partagées avec `siagriculture.gouv.sn`.

On crée donc sur ce serveur une **machine virtuelle (VM) Ubuntu 24.04 LTS**, avec la virtualisation KVM fournie par Ubuntu 14.04. La plateforme tourne dans cette VM, exactement comme sur un serveur neuf. Le site `siagriculture.gouv.sn` n'est pas modifié. Seule la configuration d'Apache reçoit un nouveau site, qui renvoie vers la VM.

### 1.2 Schéma

```text
                Internet (HTTPS 443)
                        │
        ┌───────────────┴────────────────────────────────────────┐
        │ Serveur physique Ubuntu 14.04 (HP Z840)                │
        │                                                        │
        │  Apache 2.4 (ports 80/443)                             │
        │   ├─ siagriculture.gouv.sn      → site existant (inchangé)
        │   └─ gcm.agriculture.gouv.sn    → http://192.168.122.10:8081
        │                                          │             │
        │  Réseau privé KVM 192.168.122.0/24       │             │
        │  ┌───────────────────────────────────────┴──────────┐  │
        │  │ VM « gcm » Ubuntu 24.04 — 4 cœurs, 6 Go, 100 Go   │  │
        │  │  Docker : web (nginx, 8081) → api (Java) → db     │  │
        │  └──────────────────────────────────────────────────┘  │
        └────────────────────────────────────────────────────────┘
```

La VM n'est pas joignable depuis Internet ni depuis le réseau de SENUM : seul l'Apache du serveur lui parle, sur le réseau privé `192.168.122.0/24` interne au serveur. La VM accède à Internet par le serveur (traduction d'adresses), pour les mises à jour et l'installation.

### 1.3 Valeurs utilisées dans ce manuel

Remplacez-les par vos valeurs si elles diffèrent.

| Élément | Valeur |
|---|---|
| Compte sur le serveur physique | `maer` |
| Nom de domaine de la plateforme | `gcm.agriculture.gouv.sn` (à confirmer avec SENUM) |
| Nom de la VM | `gcm` |
| Adresse privée de la VM | `192.168.122.10` |
| Adresse du serveur sur le réseau privé | `192.168.122.1` |
| Compte administrateur dans la VM | `admingcm` |
| Port de la plateforme dans la VM | `8081` |

> **Sous-domaine obligatoire** : la plateforme doit avoir son propre nom (ex. `gcm.agriculture.gouv.sn` ou `gcm.siagriculture.gouv.sn`). Elle ne peut pas être servie sous un chemin comme `https://siagriculture.gouv.sn/gcm`.

### 1.4 Notation des commandes

- `maer@serveur$` : commande à taper sur le serveur physique, dans PuTTY.
- `admingcm@gcm$` : commande à taper dans la VM (après `ssh gcm`, voir 6.4).

Ne tapez pas ces préfixes. Collez les commandes dans PuTTY avec un **clic droit**. Pour copier un texte affiché dans PuTTY, il suffit de le sélectionner à la souris.

### 1.5 Durée et interruption de service

| Étape | Durée indicative | Effet sur siagriculture |
|---|---|---|
| Installation de KVM et création de la VM | 1 h | Aucun |
| Installation de Docker et de la plateforme dans la VM | 1 h | Aucun (la VM utilise 4 cœurs sur 16) |
| Ajout du site Apache | 15 min | Aucune coupure : rechargement à chaud d'Apache |
| Tests, DNS et mise en service | selon SENUM | Aucun |

---

## 2. Ce qu'il faut demander à SENUM

Envoyez la demande dès le début : la création du DNS et du certificat peut prendre plusieurs jours.

| Demande | Détail |
|---|---|
| Enregistrement DNS | Un enregistrement `A` : `gcm.agriculture.gouv.sn` → **la même adresse IP publique que `siagriculture.gouv.sn`** |
| Certificat HTTPS | Un certificat pour `gcm.agriculture.gouv.sn`. Si SENUM demande une requête de certificat (CSR), générez-la au § 9.1 et envoyez le fichier `.csr`. |
| Pare-feu | Aucun nouveau port : les ports 80 et 443 du serveur sont déjà ouverts pour siagriculture |
| Taille des envois | Si un équipement de SENUM (pare-feu applicatif, répartiteur) est placé devant le serveur : accepter des requêtes de 25 Mo et un délai de réponse de 120 secondes |
| Flux sortants du serveur | Pendant l'installation : `cloud-images.ubuntu.com`, `archive.ubuntu.com`, `security.ubuntu.com`, `download.docker.com`, `registry-1.docker.io`, `production.cloudflare.docker.com`, `repo.maven.apache.org`, `registry.npmjs.org`, `github.com` |

Pour vérifier que le DNS est en place (depuis le serveur ou un poste Windows) :

```bash
nslookup gcm.agriculture.gouv.sn
nslookup siagriculture.gouv.sn
```

Les deux noms doivent renvoyer la même adresse.

---

## 3. État des lieux et sauvegarde du serveur (sans rien modifier)

Connectez-vous avec PuTTY sur le serveur, avec le compte `maer`.

### 3.1 Relever la configuration d'Apache

```bash
maer@serveur$ apache2 -v
maer@serveur$ ls -l /etc/apache2/sites-enabled/
maer@serveur$ sudo apache2ctl configtest
maer@serveur$ sudo apache2ctl -S
```

Notez :

1. Le résultat de `apache2ctl configtest`. Il doit afficher **`Syntax OK`**. S'il affiche une erreur, **arrêtez-vous** : Apache tourne encore avec une ancienne configuration, mais il ne redémarrerait pas. Corrigez d'abord cette erreur (ou faites-la corriger par l'administrateur de siagriculture), sinon le rechargement du § 10 couperait siagriculture.
2. Dans `ls -l`, chaque fichier de `sites-enabled` doit être un lien `-> ../sites-available/...` vers un fichier qui existe. Un nom affiché sur fond rouge (comme `siagriculture-ssl.conf` sur la capture du 15/12/2026) signale un lien cassé ou des droits particuliers : vérifiez-le avec `ls -l /etc/apache2/sites-available/`.
3. Dans `apache2ctl -S`, la façon dont le site HTTPS de siagriculture est déclaré : `*:443`, ou une adresse précise comme `10.x.x.x:443`. Le site de la plateforme devra utiliser **la même forme** (§ 10.2).

### 3.2 Relever le réseau et les ressources

```bash
maer@serveur$ ip -4 addr | grep inet
maer@serveur$ ip route
maer@serveur$ free -h
maer@serveur$ df -h /
maer@serveur$ sudo netstat -tlnp | grep -E ':(80|443|3306|5432|8081) '
maer@serveur$ sudo iptables -S | head -30
```

Vérifiez que **aucune adresse ne commence par `192.168.122.`** : ce réseau sera utilisé par la VM. Si c'est le cas, prenez un autre réseau privé, par exemple `192.168.150.0/24`, et adaptez toutes les adresses du manuel (voir le § Dépannage).

### 3.3 Sauvegarder la configuration et le site existant

```bash
maer@serveur$ mkdir -p ~/sauvegarde-avant-gcm
maer@serveur$ sudo tar czf ~/sauvegarde-avant-gcm/apache2-$(date +%F).tar.gz /etc/apache2
maer@serveur$ sudo tar czf ~/sauvegarde-avant-gcm/ssl-$(date +%F).tar.gz /etc/ssl
maer@serveur$ sudo crontab -l > ~/sauvegarde-avant-gcm/crontab-root.txt 2>/dev/null; true
maer@serveur$ sudo iptables-save > ~/sauvegarde-avant-gcm/iptables-$(date +%F).txt
maer@serveur$ ls -lh ~/sauvegarde-avant-gcm/
```

Faites aussi une sauvegarde de la base de données et des fichiers de siagriculture, selon sa procédure habituelle (par exemple `mysqldump` si le site utilise MySQL sur le port 3306), et copiez-la hors du serveur.

---

## 4. Installer la virtualisation KVM sur le serveur

### 4.1 Vérifier la virtualisation

```bash
maer@serveur$ egrep -c '(vmx|svm)' /proc/cpuinfo
```

Le résultat doit être supérieur à 0 (16 attendu). Sinon, activez « Intel Virtualization Technology (VT-x) » dans le BIOS du HP Z840 (touche F10 au démarrage), ce qui demande un redémarrage du serveur.

### 4.2 Installer les paquets

> **Ne lancez jamais `apt-get upgrade` ni `apt-get dist-upgrade` sur ce serveur** : cela mettrait à jour Apache, PHP ou la base de données de siagriculture.

```bash
maer@serveur$ sudo apt-get update
maer@serveur$ sudo apt-get install qemu-kvm libvirt-bin virtinst cloud-image-utils cpu-checker rsync
```

`apt-get update` peut afficher des erreurs sur des dépôts tiers (PPA) : elles n'empêchent pas l'installation.

**Lisez la liste affichée avant de répondre `O`** (Oui) :

- la liste « Les NOUVEAUX paquets suivants seront installés » est normale ;
- si la liste « Les paquets suivants seront mis à jour » contient `apache2`, `php`, `mysql` ou `libssl`, répondez `n` et demandez conseil avant d'aller plus loin.

Versions installées sur Ubuntu 14.04 : QEMU/KVM 2.0, libvirt 1.2.2, virtinst 0.600.4.

### 4.3 Vérifier KVM et donner les droits au compte `maer`

```bash
maer@serveur$ kvm-ok
maer@serveur$ sudo adduser maer libvirtd
```

`kvm-ok` doit afficher `KVM acceleration can be used`.

Fermez PuTTY, puis reconnectez-vous pour que l'appartenance au groupe `libvirtd` soit prise en compte. Vérifiez ensuite :

```bash
maer@serveur$ virsh -c qemu:///system list --all
maer@serveur$ virsh -c qemu:///system net-list --all
```

La première commande affiche une liste vide. La seconde affiche le réseau `default`, `active`, avec `yes` en démarrage automatique. Sinon :

```bash
maer@serveur$ sudo virsh net-start default
maer@serveur$ sudo virsh net-autostart default
```

Contrôlez l'adresse du serveur sur ce réseau privé :

```bash
maer@serveur$ ip -4 addr show virbr0
```

Elle doit être `192.168.122.1/24`.

### 4.4 Réserver l'adresse de la VM

La VM recevra toujours l'adresse `192.168.122.10`, grâce à une réservation liée à son adresse matérielle (MAC) `52:54:00:6d:a5:01` :

```bash
maer@serveur$ sudo virsh net-update default add ip-dhcp-host "<host mac='52:54:00:6d:a5:01' name='gcm' ip='192.168.122.10'/>" --live --config
maer@serveur$ sudo virsh net-dumpxml default
```

La réservation `<host mac='52:54:00:6d:a5:01' name='gcm' ip='192.168.122.10'/>` doit apparaître dans le bloc `<dhcp>`.

### 4.5 Arrêt propre de la VM avec le serveur

Quand le serveur est éteint ou redémarré, le service `libvirt-bin` demande à la VM de s'arrêter proprement, mais ne lui laisse que 30 secondes. Portez ce délai à 120 secondes :

```bash
maer@serveur$ sudo sed -i 's/^env libvirtd_shutdown_timeout=30/env libvirtd_shutdown_timeout=120/' /etc/init/libvirt-bin.conf
maer@serveur$ grep libvirtd_shutdown_timeout= /etc/init/libvirt-bin.conf
```

La seconde commande doit afficher `env libvirtd_shutdown_timeout=120`.

---

## 5. Préparer l'image Ubuntu 24.04

### 5.1 Télécharger l'image officielle

```bash
maer@serveur$ cd /var/lib/libvirt/images
maer@serveur$ sudo wget https://cloud-images.ubuntu.com/releases/noble/release/ubuntu-24.04-server-cloudimg-amd64.img
maer@serveur$ wget -qO- https://cloud-images.ubuntu.com/releases/noble/release/SHA256SUMS | grep 'amd64.img$'
maer@serveur$ sha256sum ubuntu-24.04-server-cloudimg-amd64.img
```

Le téléchargement fait environ 600 Mo. Les deux dernières commandes doivent afficher **la même empreinte**. Sinon, supprimez le fichier et recommencez le téléchargement.

### 5.2 Créer le disque de la VM (100 Go)

```bash
maer@serveur$ sudo qemu-img convert -O qcow2 ubuntu-24.04-server-cloudimg-amd64.img gcm.qcow2
maer@serveur$ sudo qemu-img resize gcm.qcow2 100G
maer@serveur$ sudo qemu-img info gcm.qcow2
```

`qemu-img info` doit afficher `virtual size: 100G`. Le fichier n'occupe sur le disque que l'espace réellement utilisé (environ 2 Go au départ) et grossit au fur et à mesure.

---

## 6. Créer et démarrer la VM

### 6.1 Clé SSH du compte `maer`

La clé permet au compte `maer` d'entrer dans la VM sans mot de passe.

```bash
maer@serveur$ ls ~/.ssh/id_ed25519.pub || ssh-keygen -t ed25519 -f ~/.ssh/id_ed25519
```

Si une clé est créée, choisissez une phrase de passe ou laissez vide (Entrée deux fois).

### 6.2 Mot de passe de `admingcm`

Ce mot de passe sert pour `sudo` dans la VM et pour la console de secours. Choisissez-en un de 12 caractères minimum et rangez-le dans le coffre-fort de mots de passe de la DSI.

```bash
maer@serveur$ HASH=$(python3 -c "import crypt,getpass; print(crypt.crypt(getpass.getpass('Mot de passe admingcm : '), crypt.mksalt(crypt.METHOD_SHA512)))")
maer@serveur$ echo "$HASH" | cut -c1-3
```

La deuxième commande doit afficher `$6$`. Le mot de passe lui-même n'est jamais écrit sur le disque : seule son empreinte chiffrée est transmise à la VM.

### 6.3 Fichiers de configuration initiale de la VM

Copiez-collez tout le bloc suivant d'un seul coup (de `CLE=` jusqu'à la dernière ligne `EOF`), dans la même session PuTTY que le § 6.2 :

```bash
CLE=$(cat ~/.ssh/id_ed25519.pub)
touch ~/gcm-user-data && chmod 600 ~/gcm-user-data
cat > ~/gcm-user-data <<EOF
#cloud-config
hostname: gcm
timezone: Africa/Dakar
ssh_pwauth: false
users:
  - name: admingcm
    groups: [sudo]
    shell: /bin/bash
    lock_passwd: false
    passwd: "$HASH"
    ssh_authorized_keys:
      - $CLE
package_update: true
packages: [ca-certificates, curl, git, rsync]
EOF
printf 'instance-id: gcm-01\nlocal-hostname: gcm\n' > ~/gcm-meta-data
```

Vérifiez le fichier, puis créez le disque de configuration :

```bash
maer@serveur$ cat ~/gcm-user-data
maer@serveur$ sudo cloud-localds /var/lib/libvirt/images/gcm-seed.iso ~/gcm-user-data ~/gcm-meta-data
```

Dans `cat`, la ligne `passwd:` doit commencer par `"$6$` et la ligne sous `ssh_authorized_keys:` par `- ssh-ed25519`.

### 6.4 Créer la VM

```bash
maer@serveur$ sudo virt-install --name gcm --ram 6144 --vcpus 4 \
  --disk path=/var/lib/libvirt/images/gcm.qcow2,format=qcow2,bus=virtio \
  --disk path=/var/lib/libvirt/images/gcm-seed.iso,device=cdrom \
  --network network=default,model=virtio,mac=52:54:00:6d:a5:01 \
  --graphics none --import --noautoconsole
maer@serveur$ sudo virsh autostart gcm
maer@serveur$ sudo virsh list --all
```

La VM `gcm` doit être `running` (en cours d'exécution). Elle redémarrera automatiquement avec le serveur.

> N'ajoutez pas l'option `--cpu host` : avec libvirt 1.2.2, elle échoue avec « Cannot find suitable CPU model ». Le processeur virtuel par défaut suffit.

Le premier démarrage prend 1 à 3 minutes (agrandissement du disque, création du compte, mises à jour). Pour le suivre :

```bash
maer@serveur$ sudo virsh console gcm
```

Appuyez sur Entrée. Quand l'invite `gcm login:` apparaît, quittez la console avec **Ctrl + ]** (sur un clavier AZERTY : Ctrl + Alt Gr + `)`, ou Ctrl + 5 selon le poste).

### 6.5 Se connecter à la VM

Créez un raccourci :

```bash
maer@serveur$ cat >> ~/.ssh/config <<'EOF'
Host gcm
    HostName 192.168.122.10
    User admingcm
EOF
maer@serveur$ chmod 600 ~/.ssh/config
maer@serveur$ ping -c 3 192.168.122.10
maer@serveur$ ssh gcm
```

À la première connexion, répondez `yes`. Vous êtes alors dans la VM. Vérifiez :

```bash
admingcm@gcm$ lsb_release -ds
admingcm@gcm$ nproc && free -h && df -h /
admingcm@gcm$ cloud-init status
admingcm@gcm$ curl -sI https://github.com | head -1
```

Résultats attendus : `Ubuntu 24.04.x LTS`, 4 processeurs, environ 6 Go de mémoire, environ 96 Go de disque, `status: done`, puis `HTTP/2 200` (accès Internet).

Pour revenir sur le serveur physique : `exit`.

Supprimez les fichiers de configuration initiale, qui ne servent plus :

```bash
maer@serveur$ rm ~/gcm-user-data ~/gcm-meta-data
maer@serveur$ unset HASH
```

---

## 7. Préparer la VM

Toutes les commandes de cette partie sont tapées **dans la VM** (`ssh gcm`).

### 7.1 Mises à jour automatiques et fichier d'échange

```bash
admingcm@gcm$ sudo apt-get update && sudo apt-get -y full-upgrade
admingcm@gcm$ sudo apt-get install -y unattended-upgrades
admingcm@gcm$ sudo dpkg-reconfigure -plow unattended-upgrades
```

Répondez « Oui » : les correctifs de sécurité de la VM s'installeront automatiquement. La VM est un Ubuntu maintenu jusqu'en 2029, contrairement au serveur physique.

```bash
admingcm@gcm$ sudo fallocate -l 2G /swapfile
admingcm@gcm$ sudo chmod 600 /swapfile
admingcm@gcm$ sudo mkswap /swapfile
admingcm@gcm$ sudo swapon /swapfile
admingcm@gcm$ echo '/swapfile none swap sw 0 0' | sudo tee -a /etc/fstab
admingcm@gcm$ sudo reboot
```

Attendez une minute, puis reconnectez-vous depuis le serveur : `ssh gcm`.

### 7.2 Pare-feu de la VM

Seul le serveur physique (réseau `192.168.122.0/24`) peut ouvrir une session SSH dans la VM :

```bash
admingcm@gcm$ sudo ufw allow from 192.168.122.0/24 to any port 22 proto tcp
admingcm@gcm$ sudo ufw --force enable
admingcm@gcm$ sudo ufw status
```

Le port 8081 de la plateforme est publié par Docker, qui contourne `ufw`. Il reste protégé car le réseau `192.168.122.0/24` n'existe qu'à l'intérieur du serveur physique.

Si vous perdez l'accès SSH à la VM, utilisez la console de secours depuis le serveur : `sudo virsh console gcm`, puis le compte `admingcm` et son mot de passe.

---

## 8. Installer Docker et la plateforme dans la VM

### 8.1 Installer Docker Engine

```bash
admingcm@gcm$ sudo install -m 0755 -d /etc/apt/keyrings
admingcm@gcm$ sudo curl -fsSL https://download.docker.com/linux/ubuntu/gpg -o /etc/apt/keyrings/docker.asc
admingcm@gcm$ sudo chmod a+r /etc/apt/keyrings/docker.asc
admingcm@gcm$ echo "deb [arch=$(dpkg --print-architecture) signed-by=/etc/apt/keyrings/docker.asc] https://download.docker.com/linux/ubuntu $(. /etc/os-release && echo "${UBUNTU_CODENAME:-$VERSION_CODENAME}") stable" | sudo tee /etc/apt/sources.list.d/docker.list > /dev/null
admingcm@gcm$ sudo mkdir -p /etc/docker
admingcm@gcm$ echo '{ "log-driver": "json-file", "log-opts": { "max-size": "20m", "max-file": "5" } }' | sudo tee /etc/docker/daemon.json
admingcm@gcm$ sudo apt-get update
admingcm@gcm$ sudo apt-get install -y docker-ce docker-ce-cli containerd.io docker-buildx-plugin docker-compose-plugin
admingcm@gcm$ sudo usermod -aG docker admingcm
admingcm@gcm$ exit
```

Reconnectez-vous (`ssh gcm`) pour l'appartenance au groupe `docker`, puis vérifiez :

```bash
admingcm@gcm$ docker version
admingcm@gcm$ docker compose version
admingcm@gcm$ docker run --rm hello-world
```

### 8.2 Récupérer la plateforme

```bash
admingcm@gcm$ sudo mkdir -p /opt/gcm && sudo chown admingcm: /opt/gcm
admingcm@gcm$ git clone https://github.com/malickBop/stock.git /opt/gcm
admingcm@gcm$ cd /opt/gcm && git log -1 --oneline
```

### 8.3 Fichier de configuration `.env`

Générez deux secrets et notez-les :

```bash
admingcm@gcm$ cd /opt/gcm
admingcm@gcm$ cp .env.example .env
admingcm@gcm$ chmod 600 .env
admingcm@gcm$ echo "POSTGRES_PASSWORD=$(openssl rand -base64 24)"
admingcm@gcm$ echo "GCM_JWT_SECRET=$(openssl rand -base64 48)"
admingcm@gcm$ nano .env
```

Dans `nano`, effacez le contenu (Ctrl + K sur chaque ligne) et écrivez, en reportant les deux secrets affichés :

```ini
COMPOSE_PROJECT_NAME=gcm
POSTGRES_DB=gcm
POSTGRES_USER=gcm
POSTGRES_PASSWORD=<valeur générée>
GCM_JWT_SECRET=<valeur générée>
GCM_DEMO_PASSWORD=
GCM_ADMIN_PASSWORD=<mot de passe initial de l'admin, 12 caractères minimum>
GCM_SEED=true
GCM_HTTP_BIND=192.168.122.10
GCM_HTTP_PORT=8081
GCM_SWAGGER=false
```

Enregistrez (Ctrl + O, Entrée) et quittez (Ctrl + X). Rangez `POSTGRES_PASSWORD`, `GCM_JWT_SECRET` et `GCM_ADMIN_PASSWORD` dans le coffre-fort de la DSI.

`GCM_HTTP_BIND=192.168.122.10` publie la plateforme sur l'adresse privée de la VM, pour que l'Apache du serveur physique puisse la joindre.

### 8.4 Démarrer la plateforme

Créez un raccourci pour la commande de production :

```bash
admingcm@gcm$ echo "alias gcm='docker compose -f /opt/gcm/docker-compose.yml -f /opt/gcm/docker-compose.prod.yml --project-directory /opt/gcm'" >> ~/.bashrc
admingcm@gcm$ source ~/.bashrc
```

Construisez et démarrez (10 à 20 minutes la première fois) :

```bash
admingcm@gcm$ cd /opt/gcm
admingcm@gcm$ gcm up -d --build
admingcm@gcm$ gcm logs -f api
```

Attendez les lignes `Started GcmApplication`, `Seed GCM : 26 structures…` et `Compte administrateur initial créé`, puis quittez l'affichage avec Ctrl + C.

```bash
admingcm@gcm$ gcm ps
admingcm@gcm$ curl -sI http://192.168.122.10:8081 | head -1
admingcm@gcm$ exit
```

Les trois conteneurs `db`, `api` et `web` doivent être `Up` et la dernière commande doit afficher `HTTP/1.1 200 OK`.

Depuis le serveur physique, vérifiez que la plateforme répond :

```bash
maer@serveur$ curl -sI http://192.168.122.10:8081 | head -1
```

Le profil de production refuse de démarrer (« Configuration de production refusée » dans `gcm logs api`) si le secret JWT fait moins de 48 octets, si le mot de passe de la base fait moins de 12 caractères, ou si `GCM_DEMO_PASSWORD` est renseigné.

---

## 9. Certificat HTTPS fourni par SENUM

Toutes les commandes de cette partie sont tapées sur le **serveur physique**.

```bash
maer@serveur$ sudo mkdir -p /etc/ssl/gcm
maer@serveur$ cd /etc/ssl/gcm
```

### 9.1 Cas A : SENUM demande une requête de certificat (CSR)

La clé privée est alors créée sur le serveur et n'en sort jamais :

```bash
maer@serveur$ sudo openssl req -new -newkey rsa:2048 -nodes -keyout gcm.key -out gcm.csr -subj "/C=SN/O=MASAE/CN=gcm.agriculture.gouv.sn"
maer@serveur$ sudo chmod 600 gcm.key
maer@serveur$ sudo cat gcm.csr
```

Copiez tout le texte affiché, de `-----BEGIN CERTIFICATE REQUEST-----` à `-----END CERTIFICATE REQUEST-----`, et envoyez-le à SENUM. SENUM renvoie le certificat (souvent `gcm.crt`) et la chaîne de l'autorité (souvent `chaine.crt`, `ca-bundle.crt` ou `intermediate.crt`). Transférez-les sur le serveur comme au § 9.2. Demandez à SENUM que le certificat porte aussi le nom `gcm.agriculture.gouv.sn` dans ses noms alternatifs (SAN) : les navigateurs l'exigent.

### 9.2 Cas B : SENUM fournit le certificat et la clé privée

Transférez les fichiers depuis votre poste Windows vers le serveur avec **WinSCP** (même adresse, compte et mot de passe que PuTTY), dans votre dossier personnel `/home/maer`, puis :

```bash
maer@serveur$ sudo mv ~/gcm.crt ~/gcm.key ~/chaine.crt /etc/ssl/gcm/
maer@serveur$ sudo chmod 600 /etc/ssl/gcm/gcm.key
```

(En cas A, seuls `gcm.crt` et `chaine.crt` sont à déplacer : `gcm.key` est déjà en place.)

Ou, en ligne de commande depuis Windows (PowerShell, si `pscp` de PuTTY est installé) :

```powershell
pscp gcm.crt gcm.key chaine.crt maer@<adresse du serveur>:/home/maer/
```

**Fichier `.pfx` ou `.p12`** (certificat et clé dans un seul fichier protégé par mot de passe) : convertissez-le d'abord :

```bash
maer@serveur$ cd /etc/ssl/gcm
maer@serveur$ sudo mv ~/gcm.pfx .
maer@serveur$ sudo openssl pkcs12 -in gcm.pfx -nocerts -nodes -out gcm.key
maer@serveur$ sudo openssl pkcs12 -in gcm.pfx -clcerts -nokeys -out gcm.crt
maer@serveur$ sudo openssl pkcs12 -in gcm.pfx -cacerts -nokeys -out chaine.crt
maer@serveur$ sudo chmod 600 gcm.key gcm.pfx
```

**Certificat au format DER** (fichier binaire `.cer` ou `.der`, illisible avec `cat`) :

```bash
maer@serveur$ sudo openssl x509 -inform der -in gcm.cer -out gcm.crt
```

### 9.3 Assembler et vérifier

Assemblez le certificat et la chaîne dans un seul fichier (Apache 2.4.37 le lit directement) :

```bash
maer@serveur$ cd /etc/ssl/gcm
maer@serveur$ sudo sh -c 'cat gcm.crt chaine.crt > gcm-complet.crt'
```

Vérifications :

```bash
maer@serveur$ sudo openssl x509 -in gcm.crt -noout -subject -issuer -dates
maer@serveur$ sudo openssl x509 -in gcm.crt -noout -modulus | openssl md5
maer@serveur$ sudo openssl rsa -in gcm.key -noout -modulus | openssl md5
```

- `subject` doit contenir `CN=gcm.agriculture.gouv.sn` (ou le nom doit figurer parmi les noms alternatifs) ;
- `notAfter` donne la date d'expiration : notez-la pour le renouvellement ;
- les deux empreintes `md5` doivent être **identiques** (la clé correspond au certificat).

---

## 10. Publier la plateforme par Apache

Toutes les commandes de cette partie sont tapées sur le **serveur physique**.

### 10.1 Activer les modules nécessaires

```bash
maer@serveur$ sudo a2enmod ssl proxy proxy_http headers
```

Les modules déjà actifs (souvent `ssl` pour siagriculture) sont signalés « already enabled ». Ne redémarrez pas Apache maintenant : le rechargement se fait au § 10.4.

### 10.2 Créer le site

Pour chaque port, reprenez la forme d'adresse relevée au § 3.1 (`apache2ctl -S`) pour le site de siagriculture **sur ce même port** :

- port 80 : si siagriculture est déclaré `*:80`, gardez `<VirtualHost *:80>` ; s'il est déclaré avec une adresse précise (ex. `10.1.2.3:80`), écrivez `<VirtualHost 10.1.2.3:80>` ;
- port 443 : de même, `*:443` ou, par exemple, `10.1.2.3:443`.

Les deux ports se règlent séparément : si siagriculture utilise `*:80` et `10.1.2.3:443`, écrivez `*:80` et `10.1.2.3:443`. Une forme différente de celle de siagriculture sur un port enverrait toutes les visites de ce port vers un seul des deux sites.

```bash
maer@serveur$ sudo nano /etc/apache2/sites-available/gcm.conf
```

Collez :

```apache
<VirtualHost *:80>
    ServerName gcm.agriculture.gouv.sn
    Redirect permanent / https://gcm.agriculture.gouv.sn/
</VirtualHost>

<VirtualHost *:443>
    ServerName gcm.agriculture.gouv.sn

    SSLEngine on
    SSLCertificateFile    /etc/ssl/gcm/gcm-complet.crt
    SSLCertificateKeyFile /etc/ssl/gcm/gcm.key
    SSLProtocol all -SSLv3 -TLSv1 -TLSv1.1
    Header always set Strict-Transport-Security "max-age=31536000"

    LimitRequestBody 26214400
    ProxyRequests Off
    ProxyPreserveHost On
    ProxyTimeout 120
    RequestHeader set X-Forwarded-Proto "https"
    ProxyPass        / http://192.168.122.10:8081/
    ProxyPassReverse / http://192.168.122.10:8081/

    ErrorLog  ${APACHE_LOG_DIR}/gcm-error.log
    CustomLog ${APACHE_LOG_DIR}/gcm-access.log combined
</VirtualHost>
```

Enregistrez (Ctrl + O, Entrée) et quittez (Ctrl + X).

| Directive | Rôle |
|---|---|
| `Redirect permanent` | Renvoie les visites en HTTP vers HTTPS |
| `SSLProtocol` | N'accepte que TLS 1.2 et plus récent |
| `Strict-Transport-Security` | Le navigateur n'utilisera plus que HTTPS pour ce site |
| `LimitRequestBody 26214400` | Autorise l'import de fichiers jusqu'à 25 Mo (scans, classeurs Excel) |
| `ProxyPreserveHost`, `X-Forwarded-Proto` | Transmettent à la plateforme le nom du site et l'usage de HTTPS |
| `ProxyTimeout 120` | Laisse 2 minutes aux états et exports volumineux |

### 10.3 Activer le site et tester la configuration

```bash
maer@serveur$ sudo a2ensite gcm
maer@serveur$ sudo apache2ctl configtest
```

**Continuez seulement si `Syntax OK` s'affiche.** En cas d'erreur, le site siagriculture n'est pas touché tant qu'Apache n'est pas rechargé : corrigez le fichier, ou désactivez le site avec `sudo a2dissite gcm`.

```bash
maer@serveur$ sudo apache2ctl -S
```

`gcm.agriculture.gouv.sn` doit apparaître sur le port 80 et sur le port 443, à côté des sites de siagriculture.

### 10.4 Recharger Apache sans coupure

```bash
maer@serveur$ sudo service apache2 reload
maer@serveur$ sudo tail -5 /var/log/apache2/error.log
```

`reload` recharge la configuration sans interrompre les visites en cours de siagriculture.

### 10.5 Tester avant l'ouverture du DNS

Depuis le serveur, en forçant le nom vers le serveur lui-même :

```bash
maer@serveur$ curl -sI -H "Host: gcm.agriculture.gouv.sn" http://127.0.0.1/ | head -3
maer@serveur$ curl -sI --resolve gcm.agriculture.gouv.sn:443:127.0.0.1 https://gcm.agriculture.gouv.sn/ | head -1
maer@serveur$ curl -sI -k --resolve gcm.agriculture.gouv.sn:443:127.0.0.1 https://gcm.agriculture.gouv.sn/ | head -1
maer@serveur$ curl -sI https://siagriculture.gouv.sn/ | head -1
```

Résultats attendus :

1. `HTTP/1.1 301 Moved Permanently` avec `Location: https://gcm.agriculture.gouv.sn/` ;
2. `HTTP/1.1 200 OK`. Si la commande n'affiche rien, la version de `curl` du serveur ne reconnaît peut-être pas l'autorité de SENUM : la ligne 3 (`-k`, sans contrôle du certificat) doit alors afficher `200 OK`, et le certificat se vérifie depuis un navigateur ;
3. `HTTP/1.1 200 OK` ;
4. siagriculture répond toujours normalement.

Depuis un poste Windows, avant que SENUM ait créé le DNS : ouvrez le Bloc-notes **en tant qu'administrateur**, ouvrez `C:\Windows\System32\drivers\etc\hosts`, ajoutez la ligne suivante, puis enregistrez :

```text
<adresse IP publique du serveur>   gcm.agriculture.gouv.sn
```

Ouvrez `https://gcm.agriculture.gouv.sn` dans le navigateur : la page de connexion s'affiche, avec le cadenas. **Retirez cette ligne du fichier `hosts` une fois le DNS en place.**

---

## 11. Mise en service

1. Vérifiez le DNS (§ 2), puis ouvrez `https://gcm.agriculture.gouv.sn` depuis un poste du ministère et depuis un poste extérieur (téléphone en 4G, par exemple).
2. Connectez-vous avec `admin` et le mot de passe `GCM_ADMIN_PASSWORD`.
3. Changez immédiatement le mot de passe de `admin`.
4. Vérifiez les référentiels importés (**Référentiels** : structures, acteurs, nomenclature, seuils, exercice en cours).
5. Créez les comptes nominatifs des agents (**Référentiels › Utilisateurs**), rattachez-les à leur acteur, constituez les commissions de réception et réglez les **Habilitations par profil**.
6. Retirez le mot de passe initial de `.env`, puis appliquez :
   ```bash
   maer@serveur$ ssh gcm
   admingcm@gcm$ cd /opt/gcm && nano .env        # laisser GCM_ADMIN_PASSWORD= vide
   admingcm@gcm$ gcm up -d
   ```
7. Mettez en place les sauvegardes (§ 12) et faites un essai de restauration.

Les états antérieurs (fichiers Excel) s'importent ensuite par **États › Reprise des états antérieurs**.

---

## 12. Sauvegardes

Trois niveaux de sauvegarde :

| Niveau | Contenu | Où | Fréquence |
|---|---|---|---|
| 1 | Base de données et fichiers de la GED | Dans la VM : `/srv/gcm/sauvegardes` | Chaque nuit à 2 h |
| 2 | Copie du niveau 1 | Sur le serveur physique : `/srv/sauvegardes-gcm` | Chaque nuit à 3 h |
| 3 | Copie du niveau 2 | Hors du serveur (serveur de sauvegarde, disque externe) | Chaque nuit ou chaque semaine |

### 12.1 Dans la VM

```bash
maer@serveur$ ssh gcm
admingcm@gcm$ sudo mkdir -p /srv/gcm/sauvegardes
admingcm@gcm$ sudo chown admingcm: /srv/gcm/sauvegardes
admingcm@gcm$ cd /opt/gcm && outils/sauvegarde.sh /srv/gcm/sauvegardes 30
admingcm@gcm$ ls -lh /srv/gcm/sauvegardes
admingcm@gcm$ crontab -e
```

(Au premier `crontab -e`, choisissez `1` pour l'éditeur `nano`.) Ajoutez la ligne :

```cron
0 2 * * * cd /opt/gcm && outils/sauvegarde.sh /srv/gcm/sauvegardes 30 >> /srv/gcm/sauvegardes/sauvegarde.log 2>&1
```

Chaque nuit, le script crée `gcm-base-AAAAMMJJ-HHMMSS.dump` (base) et `gcm-ged-AAAAMMJJ-HHMMSS.tar.gz` (fichiers), et supprime les sauvegardes de plus de 30 jours.

### 12.2 Copie sur le serveur physique

```bash
maer@serveur$ sudo mkdir -p /srv/sauvegardes-gcm
maer@serveur$ sudo chown maer: /srv/sauvegardes-gcm
maer@serveur$ chmod 700 /srv/sauvegardes-gcm
maer@serveur$ rsync -a gcm:/srv/gcm/sauvegardes/ /srv/sauvegardes-gcm/
maer@serveur$ ls -lh /srv/sauvegardes-gcm
maer@serveur$ crontab -e
```

Ajoutez la ligne :

```cron
0 3 * * * rsync -a --delete gcm:/srv/gcm/sauvegardes/ /srv/sauvegardes-gcm/ >> /srv/sauvegardes-gcm/copie.log 2>&1
```

> Si vous avez mis une phrase de passe sur la clé SSH au § 6.1, la copie automatique ne peut pas s'en servir. Créez alors une clé dédiée sans phrase de passe (`ssh-keygen -t ed25519 -f ~/.ssh/gcm_sauvegarde -N ""`), ajoutez le contenu de `~/.ssh/gcm_sauvegarde.pub` au fichier `~/.ssh/authorized_keys` de `admingcm` dans la VM, et ajoutez `IdentityFile ~/.ssh/gcm_sauvegarde` sous `Host gcm` dans `~/.ssh/config`.

### 12.3 Copie hors du serveur (obligatoire)

Une panne du disque du serveur détruirait à la fois siagriculture, la VM et les sauvegardes des niveaux 1 et 2. Copiez donc `/srv/sauvegardes-gcm` ailleurs, par exemple :

- vers un autre serveur, avec une ligne cron sur le serveur physique :
  ```cron
  30 3 * * * rsync -a /srv/sauvegardes-gcm/ sauvegarde@serveur-sauvegarde:/sauvegardes/gcm/
  ```
- ou, chaque semaine, vers un poste Windows avec WinSCP (dossier `/srv/sauvegardes-gcm`), puis sur un disque externe conservé dans un autre bâtiment.

### 12.4 Copie complète de la VM (avant une grosse mise à jour)

```bash
maer@serveur$ sudo virsh shutdown gcm
maer@serveur$ sudo virsh domstate gcm                      # attendre « shut off »
maer@serveur$ sudo cp --sparse=always /var/lib/libvirt/images/gcm.qcow2 /var/lib/libvirt/images/gcm-$(date +%F).qcow2
maer@serveur$ sudo virsh start gcm
```

La plateforme est arrêtée pendant la copie (quelques minutes). Supprimez les anciennes copies quand elles ne sont plus utiles : `sudo rm /var/lib/libvirt/images/gcm-AAAA-MM-JJ.qcow2`.

### 12.5 Restaurer une sauvegarde

La restauration **remplace toutes les données actuelles** de la plateforme. Si la sauvegarde n'est plus dans la VM, recopiez-la d'abord depuis le serveur physique :

```bash
maer@serveur$ scp /srv/sauvegardes-gcm/gcm-base-AAAAMMJJ-HHMMSS.dump /srv/sauvegardes-gcm/gcm-ged-AAAAMMJJ-HHMMSS.tar.gz gcm:/srv/gcm/sauvegardes/
```

Puis, dans la VM, restaurez la base. La base actuelle n'est supprimée qu'après la restauration réussie dans une base temporaire :

```bash
maer@serveur$ ssh gcm
admingcm@gcm$ cd /opt/gcm
admingcm@gcm$ gcm stop api web
admingcm@gcm$ gcm cp /srv/gcm/sauvegardes/gcm-base-AAAAMMJJ-HHMMSS.dump db:/tmp/restaure.dump
admingcm@gcm$ gcm exec db sh -c 'set -e; U=$POSTGRES_USER; B=$POSTGRES_DB; dropdb -U $U --if-exists gcm_restaure; createdb -U $U gcm_restaure; pg_restore -U $U -d gcm_restaure --exit-on-error /tmp/restaure.dump; dropdb -U $U $B; echo ALTER DATABASE gcm_restaure RENAME TO $B | psql -U $U -d postgres; rm /tmp/restaure.dump; echo BASE RESTAUREE'
```

Ne continuez que si `BASE RESTAUREE` s'affiche. Sinon, la base actuelle est intacte et `gcm start api web` remet la plateforme en service.

Restaurez ensuite les fichiers de la GED :

```bash
admingcm@gcm$ gcm start api
admingcm@gcm$ gcm cp /srv/gcm/sauvegardes/gcm-ged-AAAAMMJJ-HHMMSS.tar.gz api:/tmp/ged.tar.gz
admingcm@gcm$ gcm exec -u 0 api chown gcm /tmp/ged.tar.gz
admingcm@gcm$ gcm exec api sh -c 'set -e; rm -rf /tmp/ged-restaure; mkdir /tmp/ged-restaure; tar -C /tmp/ged-restaure -xzf /tmp/ged.tar.gz; test -d /tmp/ged-restaure/ged; find /data/ged -mindepth 1 -delete; cp -a /tmp/ged-restaure/ged/. /data/ged/; rm -rf /tmp/ged-restaure /tmp/ged.tar.gz; echo GED RESTAUREE'
admingcm@gcm$ gcm start web
```

Faites un essai de restauration au moins une fois avant la mise en service, puis une fois par trimestre.

---

## 13. Exploitation courante

### 13.1 Sur le serveur physique

| Action | Commande |
|---|---|
| État de la VM | `sudo virsh list --all` |
| Démarrer la VM | `sudo virsh start gcm` |
| Arrêter proprement la VM | `sudo virsh shutdown gcm` |
| Forcer l'arrêt (VM bloquée) | `sudo virsh destroy gcm` (équivaut à couper le courant de la VM) |
| Console de secours | `sudo virsh console gcm`, puis Ctrl + ] pour quitter |
| Entrer dans la VM | `ssh gcm` |
| Journaux Apache de la plateforme | `sudo tail -f /var/log/apache2/gcm-access.log /var/log/apache2/gcm-error.log` |
| Mémoire et processeur | `top` (la VM apparaît sous le nom `qemu-system-x86_64` ou `kvm`) |
| Espace disque | `df -h /` et `sudo du -h /var/lib/libvirt/images` |
| Expiration du certificat | `sudo openssl x509 -in /etc/ssl/gcm/gcm.crt -noout -enddate` |

### 13.2 Dans la VM

| Action | Commande |
|---|---|
| État des conteneurs | `gcm ps` |
| Journaux de l'application | `gcm logs --tail 200 api` |
| Redémarrer l'application | `gcm restart api` |
| Arrêter / démarrer la plateforme | `gcm stop` / `gcm start` |
| Espace disque | `df -h /` et `docker system df` |
| Nettoyer les anciennes images après une mise à jour | `docker image prune -f` |

### 13.3 Mettre à jour la plateforme

```bash
maer@serveur$ ssh gcm
admingcm@gcm$ cd /opt/gcm
admingcm@gcm$ outils/sauvegarde.sh /srv/gcm/sauvegardes 30
admingcm@gcm$ git pull
admingcm@gcm$ gcm up -d --build
admingcm@gcm$ gcm logs -f api
```

Attendez `Started GcmApplication`, puis Ctrl + C. Les migrations de la base s'appliquent automatiquement. Demandez aux agents de recharger la page avec Ctrl + F5.

### 13.4 Mettre à jour le système de la VM

Les correctifs de sécurité s'installent automatiquement. Une fois par mois :

```bash
admingcm@gcm$ sudo apt-get update && sudo apt-get -y full-upgrade
admingcm@gcm$ ls /var/run/reboot-required && sudo reboot
```

Les conteneurs redémarrent seuls avec la VM. Ces mises à jour ne concernent que la VM, pas le serveur physique.

### 13.5 Renouveler le certificat

Un mois avant la date d'expiration, demandez le nouveau certificat à SENUM (avec une nouvelle CSR si nécessaire, § 9.1). Remplacez les fichiers dans `/etc/ssl/gcm`, refaites l'assemblage et les vérifications du § 9.3, puis :

```bash
maer@serveur$ sudo apache2ctl configtest && sudo service apache2 reload
```

### 13.6 Après un redémarrage du serveur physique

La VM et la plateforme redémarrent automatiquement. Vérifiez, 3 minutes après le redémarrage :

```bash
maer@serveur$ sudo virsh list --all
maer@serveur$ curl -sI http://192.168.122.10:8081 | head -1
```

---

## 14. Retour arrière (désinstallation complète)

Si l'installation doit être annulée, ces commandes remettent le serveur dans son état initial, sans toucher à siagriculture.

```bash
maer@serveur$ sudo a2dissite gcm
maer@serveur$ sudo apache2ctl configtest && sudo service apache2 reload
maer@serveur$ sudo virsh destroy gcm
maer@serveur$ sudo virsh undefine gcm
maer@serveur$ sudo rm /var/lib/libvirt/images/gcm.qcow2 /var/lib/libvirt/images/gcm-seed.iso /var/lib/libvirt/images/ubuntu-24.04-server-cloudimg-amd64.img
maer@serveur$ sudo rm /etc/apache2/sites-available/gcm.conf
```

**Attention** : `virsh undefine` et la suppression de `gcm.qcow2` effacent définitivement toutes les données de la plateforme. Faites d'abord une sauvegarde (§ 12) si elles doivent être conservées.

Pour retirer aussi KVM (facultatif) :

```bash
maer@serveur$ sudo apt-get remove qemu-kvm libvirt-bin virtinst cloud-image-utils
```

---

## 15. Dépannage

| Symptôme | Cause probable et solution |
|---|---|
| `kvm-ok` : « KVM acceleration can NOT be used » | Virtualisation désactivée dans le BIOS (F10 au démarrage du HP Z840 › Security › System Security › Virtualization Technology) |
| `virt-install` : « Cannot find suitable CPU model » | Option `--cpu host` ajoutée : la retirer (§ 6.4) |
| `virt-install` : « Permission denied » sur `/dev/kvm` | Le groupe `libvirtd` n'est pas encore pris en compte : se déconnecter de PuTTY et se reconnecter, ou lancer la commande avec `sudo` |
| La VM ne répond pas au `ping` sur `192.168.122.10` | Premier démarrage pas terminé (attendre 3 minutes, suivre avec `sudo virsh console gcm`) ; réservation absente (`sudo virsh net-dumpxml default`) ; adresse réellement obtenue : `cat /var/lib/libvirt/dnsmasq/default.leases` |
| `ssh gcm` : « Permission denied (publickey) » | La clé de `maer` n'a pas été transmise : se connecter par `sudo virsh console gcm` avec `admingcm` et son mot de passe, puis coller le contenu de `~/.ssh/id_ed25519.pub` (du serveur) dans `~/.ssh/authorized_keys` de la VM |
| La VM n'a pas accès à Internet | `cat /proc/sys/net/ipv4/ip_forward` sur le serveur doit afficher `1` ; un pare-feu du serveur (règles `iptables`) peut bloquer la traduction d'adresses de libvirt : `sudo service libvirt-bin restart` recrée ses règles |
| Le réseau `192.168.122.0/24` est déjà utilisé sur le serveur | Avant de créer la VM : `sudo virsh net-edit default`, remplacer `192.168.122` par `192.168.150` partout, puis `sudo virsh net-destroy default && sudo virsh net-start default`. Adapter ensuite toutes les adresses du manuel |
| `gcm logs api` : « Configuration de production refusée » | Corriger `.env` comme indiqué dans le message (§ 8.3), puis `gcm up -d` |
| `apache2ctl configtest` en erreur après l'ajout du site | Lire la ligne indiquée ; si le doute subsiste : `sudo a2dissite gcm`, puis `configtest` doit redevenir `Syntax OK` |
| Le nom `gcm.agriculture.gouv.sn` affiche siagriculture | Forme d'adresse différente de celle de siagriculture (`*:443` contre `10.x.x.x:443`) : voir § 10.2 |
| 502 Proxy Error / 503 Service Unavailable | VM arrêtée (`sudo virsh list --all`) ou plateforme arrêtée (`ssh gcm`, puis `gcm ps`) |
| 413 Request Entity Too Large à l'import d'un scan | `LimitRequestBody` absent du site Apache, ou limite d'un équipement de SENUM placé devant le serveur |
| Le navigateur signale un certificat invalide | Chaîne de l'autorité absente de `gcm-complet.crt` (§ 9.3), certificat expiré, ou nom différent de `gcm.agriculture.gouv.sn` |
| Page blanche ou ancienne interface après une mise à jour | Recharger avec Ctrl + F5 ; vérifier que `gcm up -d --build` a bien été utilisé |
| « Trop d'échecs de connexion pour ce compte » | Compte bloqué 15 minutes après 5 mots de passe erronés ; l'administrateur le débloque en définissant un nouveau mot de passe |
| siagriculture ralentit | Vérifier avec `top` sur le serveur ; réduire la mémoire de la VM : `sudo virsh shutdown gcm`, puis `sudo virsh setmaxmem gcm 4G --config`, `sudo virsh setmem gcm 4G --config` et `sudo virsh start gcm` |

---

## 16. Récapitulatif

| N° | Étape | Où | Contrôle de réussite |
|---|---|---|---|
| 1 | Demande DNS et certificat à SENUM | — | `nslookup` renvoie l'adresse du serveur |
| 2 | État des lieux et sauvegarde | Serveur | `apache2ctl configtest` : `Syntax OK` |
| 3 | Installation de KVM | Serveur | `kvm-ok` ; réseau `default` actif |
| 4 | Image Ubuntu 24.04 et disque de 100 Go | Serveur | Empreintes `sha256` identiques |
| 5 | Création de la VM | Serveur | `ssh gcm` fonctionne ; `cloud-init status` : `done` |
| 6 | Préparation de la VM | VM | `ufw status` actif ; mises à jour automatiques |
| 7 | Docker et plateforme | VM | `curl -sI http://192.168.122.10:8081` : `200 OK` |
| 8 | Certificat SENUM | Serveur | Empreintes `md5` de la clé et du certificat identiques |
| 9 | Site Apache | Serveur | `configtest` OK ; `curl --resolve` : `200 OK` ; siagriculture répond |
| 10 | Mise en service | Navigateur | Connexion `admin`, mot de passe changé |
| 11 | Sauvegardes | VM et serveur | Fichiers présents dans `/srv/sauvegardes-gcm` ; restauration essayée |
