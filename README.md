# MedAgenda

Application de bureau en français pour gérer les patients, les praticiens et les rendez-vous d’un cabinet fictif. Pour l’utiliser sur votre ordinateur, lancez le serveur dans un terminal, puis ouvrez l’interface graphique dans un deuxième terminal.

## 1. Installer Java 21 et Maven

Installez le JDK 21 et Apache Maven. [Télécharger le JDK 21](https://adoptium.net/temurin/releases/?version=21) · [Installer Maven](https://maven.apache.org/install.html)

Sur Linux Mint 22 ou Ubuntu 24.04, vous pouvez utiliser cette commande si ces paquets manquent.

```sh
sudo apt install openjdk-21-jdk maven libgtk-3-0t64
```

Ouvrez un terminal dans le dossier du projet qui contient `pom.xml`, puis vérifiez la version de Java utilisée par Maven.

```sh
mvn -v
```

La sortie doit indiquer `Java version: 21.x`. Si Maven utilise Java 17 alors que Java 21 est installé, pointez `JAVA_HOME` vers le JDK 21. Sur Linux x86-64 avec OpenJDK installé via APT, exécutez ces commandes dans chaque terminal utilisé pour MedAgenda.

```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export PATH="$JAVA_HOME/bin:$PATH"
mvn -v
```

Prévoyez une connexion Internet au premier lancement pour que Maven télécharge les dépendances. Sous Linux, lancez le client depuis votre session de bureau avec GTK 3. [Prérequis de JavaFX 21](https://openjfx.io/highlights/21/)

## 2. Démarrer le serveur

Dans le **terminal 1**, à la racine du projet, lancez cette commande.

```sh
mvn compile exec:java
```

Attendez le message `MedAgenda écoute sur 127.0.0.1:5050.` et laissez ce terminal ouvert. Au premier démarrage, le serveur crée la base H2, les comptes fictifs et un agenda de démonstration.

## 3. Ouvrir le client et se connecter

Dans le **terminal 2**, ouvrez le même dossier, puis lancez la fenêtre MedAgenda.

```sh
mvn javafx:run
```

Dans la fenêtre **Connexion**, gardez l’**Adresse du serveur** `127.0.0.1` et le **Port** `5050`. Pour essayer l’agenda, saisissez l’identifiant `secretariat` et le mot de passe `SecreDemo21!`, puis cliquez sur **Se connecter**.

Pour essayer deux rôles en même temps, ouvrez un **terminal 3**, relancez `mvn javafx:run` depuis le même dossier et connectez-vous avec le compte praticien ou administrateur.

Pour arrêter MedAgenda, fermez les fenêtres clientes, puis tapez `Ctrl+C` dans le terminal du serveur. Les données sont conservées dans `data/medagenda.mv.db` et reprises au prochain démarrage.

## Comptes fictifs

| Rôle | Identifiant | Mot de passe |
| --- | --- | --- |
| Secrétaire | `secretariat` | `SecreDemo21!` |
| Praticien, Dr Lina Benali | `praticien` | `PratiDemo21!` |
| Praticien, Dr Yassine Amrani | `praticien2` | `PratiDemo22!` |
| Administrateur | `admin` | `AdminDemo21!` |

- La secrétaire crée et modifie les fiches patients, consulte les créneaux, réserve, déplace et annule. Elle filtre l’agenda par période, praticien, patient ou statut, consulte les statistiques et échange les CSV des patients et de l’agenda.
- Le praticien consulte son propre agenda et les coordonnées des patients liés à ses rendez-vous. Il peut clôturer ses rendez-vous confirmés.
- L’administrateur crée et modifie les praticiens, leurs horaires et les créneaux. Il crée, modifie ou désactive les comptes, et importe ou exporte les praticiens.

Un rendez-vous annulé reste visible dans l’historique et les statistiques, et libère son créneau. Un rendez-vous clôturé conserve sa place dans l’agenda. Un horaire ne peut pas être modifié si cela place des créneaux disponibles ou réservés à venir hors de la plage de travail. Une modification des droits, du mot de passe ou de l’état d’un compte oblige celui-ci à se reconnecter.

## Dépannage

| Problème | Que faire |
| --- | --- |
| La commande `mvn` est introuvable | Installez Maven ou ajoutez son dossier `bin` au `PATH`, puis ouvrez un nouveau terminal. |
| Maven indique une autre version de Java ou affiche `release version 21 not supported` | Configurez `JAVA_HOME` avec le JDK 21 et relancez `mvn -v` dans le terminal concerné. |
| Le client affiche **Serveur inaccessible** | Vérifiez que le terminal du serveur affiche le message d’écoute et que l’adresse et le port saisis correspondent. |
| Le port `5050` est déjà utilisé | Fermez l’autre serveur MedAgenda ou lancez-le avec un port libre, par exemple `mvn "-Dmedagenda.port=5051" compile exec:java`. Saisissez ensuite `5051` dans le client. |

## Autres configurations

**Plusieurs ordinateurs sur le même réseau local.** Depuis le poste serveur, remplacez `192.168.1.20` par l’adresse IPv4 locale de ce poste, puis lancez la commande suivante. Sur chaque autre poste, ouvrez le client avec `mvn javafx:run` et saisissez l’adresse IPv4 du serveur et le port `5050`. Si le pare-feu du serveur filtre les connexions entrantes, autorisez ce port TCP pour le réseau local de démonstration. Les échanges TCP sont en clair. Utilisez exclusivement des données fictives.

```sh
mvn "-Dmedagenda.bind=192.168.1.20" compile exec:java
```

**Une base de démonstration distincte.** Arrêtez le serveur en cours, puis relancez-le avec un autre fichier de base.

```sh
mvn "-Dmedagenda.db=jdbc:h2:file:./data/autre-demo" compile exec:java
```

## Fichiers CSV

Dans **Fichiers CSV**, importez `demo/patients_demo.csv` avec le compte secrétaire, puis `demo/rendezvous.csv` avec ce même compte. L’agenda de cet exemple utilise les 8 et 9 février 2027 et les praticiens déjà présents. Le compte administrateur peut importer `demo/praticiens.csv` séparément.

Les CSV utilisent UTF-8, des virgules, un en-tête et une ligne par enregistrement. Les guillemets entourent les champs qui contiennent une virgule ou des guillemets, écrits en double. Les dates de rendez-vous suivent le format ISO local `AAAA-MM-JJTHH:mm`. La taille maximale par fichier est de 4 Mio.

| Fichier | Colonnes |
| --- | --- |
| `patients_demo.csv` | `id,nom,telephone,email` |
| `praticiens.csv` | `id,nom,specialite` |
| `rendezvous.csv` | `id,patientId,creneauId,praticienId,debut,fin,motifAdministratif,statut` |

L’import ajoute des lignes et signale les identifiants déjà utilisés. Pour importer un agenda, les patients et praticiens référencés doivent exister. Un créneau manquant peut être créé si sa plage respecte les horaires et ne chevauche aucun autre créneau. Si le créneau existe, ses références et ses heures doivent correspondre. Une erreur annule le fichier entier et indique la ligne à corriger.

## Architecture et exigences Java

| Exigence | Mise en œuvre |
| --- | --- |
| MVC, JavaFX, FXML et CSS | Modèles dans `model`, contrôleurs dans `ui`, vues et thème dans `src/main/resources/fr/medagenda/ui`. Les vues adaptent les destinations et les actions au rôle. |
| Collections | `CabinetDao.patients` et `CabinetDao.praticiens` construisent les `Map<Integer, Patient>` et `Map<Integer, Praticien>` depuis H2. `CabinetDao.agenda` fournit la `List<RendezVous>`. `Csv.importer` utilise un `Set<Integer>` pour repérer les doublons du fichier et de la base. Les collections sont locales à l’opération. |
| Streams | `AgendaService.filtrer` utilise `filter` pour les dates, le statut, le patient et le praticien, et `sorted` pour l’ordre chronologique. `statistiques` utilise `groupingBy` et `counting` pour les totaux par statut et praticien. |
| JDBC et transactions | `Base.requete` et `Base.modifier` utilisent des `PreparedStatement`. `Base.transaction` fait le `commit` ou le `rollback`. `AgendaService.deplacer` réserve le nouveau créneau, transfère le rendez-vous et libère l’ancien dans la même transaction. |
| Synchronisation | `Base.transaction` synchronise les écritures. `CabinetDao.changerEtat` vérifie l’état attendu dans son UPDATE. La colonne calculée unique `RendezVous.occupation` protège également la réservation dans `schema.sql`. Elle vaut NULL pour un rendez-vous annulé. |
| Threads et sockets | `Serveur.servir` accepte les connexions avec `ServerSocket` et lance un traitement par client via un `ExecutorService` de threads virtuels. `Client.appeler` utilise `Socket`. `MedAgenda.executer` lance notamment la génération d’agenda et les opérations CSV hors du thread JavaFX. |
| CSV | `Csv.importer` et `Csv.exporter` valident et sérialisent les données. `FichiersControleur.lire` et `ecrire` synchronisent les accès dans le client. L’export écrit dans un fichier temporaire puis remplace atomiquement la destination. |
| Authentification | `CabinetService.connecter` vérifie les mots de passe protégés par PBKDF2 et sel aléatoire. `CabinetService.executer` vérifie la session et le rôle côté serveur, puis applique le périmètre des praticiens. |

Le taux d’annulation est égal au nombre de rendez-vous annulés divisé par le total de la période, multiplié par 100. Une période vide affiche 0 %.

## Protocole TCP

Une connexion représente une session. Le premier message est `CONNEXION` avec l’identifiant et le mot de passe. Après authentification, chaque requête contient une ligne avec le nom d’une `Action` et ses paramètres. Il y a une réponse par requête. La première ligne de réponse contient `OK` ou les champs `ERREUR` et message. Les lignes suivantes d’une réponse `OK` contiennent éventuellement les résultats. La connexion se ferme à la déconnexion. L’énumération `Action` recense les commandes, les droits et le nombre de paramètres.

L’encodage de `Protocole` commence par un entier 32 bits big-endian contenant le nombre de lignes. Chaque ligne contient le nombre de champs, puis pour chaque champ un entier 32 bits big-endian donnant sa longueur en octets suivi du texte UTF-8. Les identifiants, les dates et les statuts sont transportés en texte. Par exemple, la ligne `[PATIENTS, Nora]` recherche le nom ou l’identifiant dans les fiches patients. Les messages sont limités à 8 Mio de texte et les réponses à 100 000 lignes.

## Tests

```sh
mvn test
```

Les tests JUnit démarrent un serveur TCP sur un port libre, une base temporaire et de vrais clients sockets. Ils vérifient notamment les deux demandes simultanées, la libération d’un créneau annulé, le rejet d’une date CSV mal formée avec rollback et les restrictions par rôle. Ils couvrent aussi le déplacement transactionnel, la contrainte SQL, les trois CSV de démonstration, les statistiques, la validation des données et la persistance.
