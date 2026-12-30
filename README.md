# MedAgenda

Application de bureau pour gérer les patients, les praticiens et les rendez-vous d’un cabinet fictif. Le client JavaFX communique par TCP avec le serveur, qui utilise H2 par défaut et prend aussi en charge MySQL.

## Installation

Installez le **JDK 21** et **Maven**. Le premier lancement télécharge les dépendances.

### Windows (PowerShell)

1. Installez le [JDK Temurin 21](https://adoptium.net/temurin/releases/?version=21) avec le fichier `.msi` et activez l’option `JAVA_HOME`. [Guide d’installation Windows](https://adoptium.net/installation/windows/)
2. Extrayez l’[archive binaire ZIP de Maven](https://maven.apache.org/download.cgi) et ajoutez son dossier `bin` au `Path` utilisateur dans les variables d’environnement de Windows. Ouvrez une nouvelle fenêtre PowerShell. [Guide Maven](https://maven.apache.org/install.html)
3. Exécutez `mvn -v`. Si Maven indique une autre version de Java, adaptez le chemin du JDK et répétez ces commandes dans chaque fenêtre PowerShell utilisée.

   ```powershell
   $env:JAVA_HOME = 'C:\chemin\vers\jdk-21'
   $env:Path = "$env:JAVA_HOME\bin;$env:Path"
   mvn -v
   ```

### Linux

Sur Linux Mint 22 ou Ubuntu 24.04, installez les paquets nécessaires, puis exécutez `mvn -v`.

```sh
sudo apt install openjdk-21-jdk maven libgtk-3-0t64
```

Si Maven indique Java 17, sélectionnez le JDK 21 dans chaque terminal. Chemin pour OpenJDK installé via APT sur Linux x86-64.

```sh
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
mvn -v
```

Lancez le client depuis une session graphique avec GTK 3. [Prérequis de JavaFX 21](https://openjfx.io/highlights/21/)

## Lancement

Dans chaque terminal, ouvrez le dossier qui contient [`pom.xml`](pom.xml) et vérifiez que `mvn -v` indique **Java 21**.

**Terminal 1 · Serveur**

```sh
mvn compile exec:java
```

Attendez `MedAgenda écoute sur 127.0.0.1:5050.` et laissez le terminal ouvert.

**Terminal 2 · Client**

```sh
mvn javafx:run
```

Quand Maven affiche `javafx-maven-plugin:0.0.8:run`, passez à la fenêtre **MedAgenda** et saisissez vos identifiants. Le client utilise `127.0.0.1:5050` par défaut. Pour ouvrir un second client, répétez la commande dans un autre terminal.

Pour arrêter l’application, fermez les clients, puis appuyez sur `Ctrl+C` dans le terminal du serveur. La base H2 est conservée dans `data/medagenda.mv.db`.

## MySQL Workbench

Sur MySQL Server 8.0.16 ou plus récent, créez une base vide depuis Workbench ou le client MySQL.

```sql
CREATE DATABASE IF NOT EXISTS medagenda CHARACTER SET utf8mb4;
```

Le compte MySQL doit avoir les droits `CREATE`, `REFERENCES`, `SELECT`, `INSERT`, `UPDATE` et `DELETE` sur cette base. Sous Bash, créez `.env` à partir de [`.env.example`](.env.example) et renseignez l’URL, l’identifiant et le mot de passe. Git ignore `.env`. Dans le terminal du serveur, chargez les variables puis démarrez MedAgenda.

```bash
set -a
source ./.env
set +a
mvn compile exec:java
```

Sous PowerShell, définissez `$env:MEDAGENDA_DB_URL`, `$env:MEDAGENDA_DB_USER` et `$env:MEDAGENDA_DB_PASSWORD` dans le terminal du serveur avant de lancer la même commande Maven.

Le serveur crée les tables à partir du [schéma MySQL](src/main/resources/schema-mysql.sql) et initialise une base vide avec les données de démonstration. Dans Workbench, connectez-vous en **Standard TCP/IP** sur `127.0.0.1:3306` et actualisez **Schemas** pour afficher `medagenda`. Les données H2 restent dans leur fichier.

## Démonstration

| Rôle | Identifiant | Mot de passe |
| --- | --- | --- |
| Secrétaire | `secretariat` | `SecreDemo21!` |
| Praticien · Dr Lina Benali | `lina.benali` | `LinaDemo27!` |
| Praticien · Dr Yassine Amrani | `yassine.amrani` | `YassineDemo27!` |
| Administrateur | `admin` | `AdminDemo21!` |

Dans **Fichiers CSV**, le compte secrétaire peut importer [`patients_demo.csv`](demo/patients_demo.csv) puis [`rendezvous.csv`](demo/rendezvous.csv). Consultez ensuite l’agenda des 8 et 9 février 2027. Le compte administrateur importe [`praticiens.csv`](demo/praticiens.csv) séparément. Les fichiers d’exemple montrent les en-têtes et le format attendu.

Pour connecter un client depuis un autre poste du réseau local, remplacez l’adresse d’exemple par l’IPv4 du serveur.

```sh
mvn "-Dmedagenda.bind=192.168.1.20" compile exec:java
```

Définissez la même adresse dans le terminal du client avant de le lancer.

```sh
export MEDAGENDA_SERVER_HOST=192.168.1.20
mvn javafx:run
```

Sous PowerShell, utilisez `$env:MEDAGENDA_SERVER_HOST = '192.168.1.20'`. Si nécessaire, autorisez les connexions TCP entrantes sur le port `5050` pour le réseau local. Le protocole est en clair. Utilisez uniquement des données fictives.

## Dépannage

| Symptôme | Solution |
| --- | --- |
| `mvn` introuvable | Ajoutez le dossier `bin` de Maven au `Path`, puis ouvrez un nouveau terminal. |
| `UnsupportedClassVersionError` (`65.0` / `61.0`) ou `release version 21 not supported` | Réglez `JAVA_HOME` sur le JDK 21 dans le terminal concerné. |
| **Serveur inaccessible** | Vérifiez que le serveur écoute et que `MEDAGENDA_SERVER_HOST` et `MEDAGENDA_SERVER_PORT` correspondent à sa configuration. |
| Port `5050` occupé | Lancez le serveur avec `mvn "-Dmedagenda.port=5051" compile exec:java`. Définissez `MEDAGENDA_SERVER_PORT=5051` dans le terminal du client avant de le lancer. |

## Tests et référence technique

```sh
mvn test
```

Le test JavaFX utilise un vrai serveur TCP et une base H2 temporaire. Sous Linux, lancez-le depuis une session graphique, avec un port local libre.

```sh
MEDAGENDA_UI_TEST=1 MEDAGENDA_SERVER_PORT=15084 mvn test
```

[Tests JUnit](src/test/java/fr/medagenda/MedAgendaTest.java) · [Schéma H2](src/main/resources/schema.sql) · [Vues FXML et CSS](src/main/resources/fr/medagenda/ui/)

| Sujet | Classes et méthodes |
| --- | --- |
| Collections | `CabinetDao.patients` et `CabinetDao.praticiens` pour les maps, `CabinetDao.agenda` pour la liste, `Csv.importer` pour l’ensemble des identifiants. |
| Streams | `AgendaService.filtrer` pour `filter` et `sorted`, `AgendaService.statistiques` pour `groupingBy` et `counting`. |
| JDBC et transactions | `Base.requete` et `Base.modifier` préparent les requêtes. `Base.transaction` valide ou annule notamment le déplacement effectué par `AgendaService.deplacer`. |
| Synchronisation | `Base.transaction` synchronise les écritures. `CabinetDao.changerEtat` vérifie l’état du créneau, protégé aussi par une contrainte d’unicité en base. |
| Sockets et threads | `Serveur.servir` utilise `ServerSocket` et un `ExecutorService`. `Client.appeler` utilise `Socket`. `MedAgenda.executer` travaille en arrière-plan. |
| CSV | `Csv.importer` et `Csv.exporter` gèrent le format. `FichiersControleur.lire` et `FichiersControleur.ecrire` synchronisent les accès aux fichiers. |

Chaque connexion TCP commence par `CONNEXION`. Le client envoie ensuite une ligne avec le nom de l’[`Action`](src/main/java/fr/medagenda/network/Action.java) et ses arguments. La réponse commence par `OK`, éventuellement suivi de résultats, ou `ERREUR` avec un message. [`Protocole`](src/main/java/fr/medagenda/network/Protocole.java) encode les nombres de lignes et de champs ainsi que les longueurs sur 32 bits big-endian. Le texte est en UTF-8.
