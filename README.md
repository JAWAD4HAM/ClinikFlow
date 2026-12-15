# MedAgenda

Application desktop en français pour gérer les patients, les praticiens et les rendez-vous d’un cabinet fictif. Le client JavaFX communique avec le serveur par socket TCP. Le serveur applique les droits et accède seul à la base H2 persistante.

## Installation et lancement

Installez un JDK 21 et Maven, puis vérifiez que `mvn -v` indique Java 21. JavaFX, H2 et JUnit sont résolus par Maven au premier lancement. Sous Linux, JavaFX utilise GTK 3 et nécessite une session graphique. [Documentation JavaFX](https://openjfx.io/highlights/21/)

Depuis le répertoire du projet, compilez et lancez le serveur.

```sh
mvn compile exec:java
```

Dans un deuxième terminal, ouvrez un client.

```sh
mvn javafx:run
```

Lancez la même commande dans un autre terminal pour ouvrir un second client. L’écran de connexion utilise par défaut `127.0.0.1` et le port `5050`.

Pour une démonstration sur le réseau local, lancez le serveur avec `mvn -Dmedagenda.bind=0.0.0.0 compile exec:java`, puis saisissez son adresse IPv4 locale sur les postes clients. Le port se configure côté serveur avec `-Dmedagenda.port=5050` et côté client à la connexion. Utilisez uniquement le réseau local de démonstration et des données fictives. Les échanges TCP sont en clair.

La base se crée dans `data/medagenda.mv.db`. Au premier démarrage, le serveur crée les comptes, les patients, les horaires et un agenda fictif pour les jours ouvrés à venir. Les lancements suivants reprennent les données existantes. L’option serveur `-Dmedagenda.db=jdbc:h2:file:./data/autre-demo` permet de démarrer une autre démonstration sans toucher à la première base.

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
