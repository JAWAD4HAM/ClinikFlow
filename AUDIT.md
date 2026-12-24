# Audit ClinikFlow · Mini-projet 04

**Date** 24 décembre 2026

**Référence** Cahier des charges « Gestion des consultations d’un cabinet médical », fichier `java`, sections 1 à 7.

**Périmètre** ClinikFlow, révision de départ `0e33e2e`, avec les corrections de cet audit. Les exécutions utilisent une copie de travail isolée et des données fictives. Le dépôt ResourceShare est hors périmètre.

## Résultat

Les 24 exigences obligatoires recensées sont conformes selon les preuves indiquées ci-dessous, soit **100 % (24/24)**. Les quatre scénarios minimaux ont été vérifiés. Le projet est prêt pour une démonstration et un rendu académique sur Linux avec des données fictives, dans le périmètre testé.

## Matrice des exigences

| ID | Exigence obligatoire | Statut et preuve |
| --- | --- | --- |
| 01 | Gestion administrative d’un cabinet avec des données fictives | Conforme. Les fiches, motifs administratifs, créneaux et rendez-vous sont gérés. Le serveur et les imports de test ont utilisé les jeux fictifs du projet. |
| 02 | Secrétaire · enregistrer les patients et planifier | Conforme. Le client JavaFX montre les vues Agenda, Patients et Créneaux. Les tests TCP exercent la création, la mise à jour et la réservation. |
| 03 | Praticien · consulter son agenda et mettre à jour le statut | Conforme. Les comptes de deux praticiens reçoivent chacun leur agenda, même lorsqu’ils demandent celui d’un autre. Le praticien autorisé clôture un rendez-vous via TCP. |
| 04 | Administrateur · gérer les comptes et horaires | Conforme. Les vues JavaFX sont accessibles et les tests TCP créent un praticien et son compte, modifient et suppriment un horaire, et désactivent un compte ouvert. |
| 05 | Modèle Java et relations Patient, Praticien, Créneau, RendezVous | Conforme. Records typés, dates et heures Java, énumérations et clés étrangères. Les schémas H2 et MySQL ont été chargés sur des bases neuves. |
| 06 | Fiches administratives avec champs obligatoires et validation du contact | Conforme. Le formulaire patient rejette une fiche vide. Les tests TCP couvrent téléphone et e-mail invalides, puis création et modification valides. |
| 07 | Horaires et créneaux disponibles par praticien | Conforme. Les tests vérifient création, modification et suppression des horaires, contrôle des chevauchements et changement de disponibilité d’un créneau. |
| 08 | Prendre un rendez-vous | Conforme. Le test TCP enregistre un rendez-vous et lit la ligne confirmée. |
| 09 | Déplacer un rendez-vous | Conforme. Un déplacement vers un créneau occupé conserve la réservation initiale. Un déplacement valide transfère l’occupation. |
| 10 | Annuler un rendez-vous | Conforme. Le rendez-vous demeure dans l’historique annulé, disparaît de l’agenda actif et son créneau est réattribuable. |
| 11 | Clôturer un rendez-vous | Conforme. Le test TCP vérifie le passage à `CLOTURE` par le praticien affecté et le refus pour l’autre praticien. La commande est présente dans JavaFX. |
| 12 | Prévenir les doubles réservations | Conforme. Deux clients sur le même créneau produisent une seule réservation sur H2 et MySQL. Les régressions couvrent aussi les chevauchements de rendez-vous d’un même patient à la création, au déplacement et à l’import. |
| 13 | Empêcher les rendez-vous hors horaires | Conforme. Le serveur refuse la création hors plage et la réactivation d’un créneau non couvert. La suppression d’un horaire qui couvre un créneau actif échoue. |
| 14 | Rechercher par date, praticien, patient et statut | Conforme. Les filtres sont présents dans JavaFX selon le rôle. Les tests TCP vérifient une correspondance et chaque critère d’exclusion. |
| 15 | Importer et exporter agenda et listes administratives en CSV | Conforme. Les trois fichiers sont importés et les trois contenus exportés via TCP avec leurs règles d’accès. Les contrôles JavaFX sont présents pour chaque rôle autorisé. |
| 16 | Statistiques par période et taux d’annulation | Conforme. Le test TCP vérifie les totaux par statut, le taux calculé et une période vide. La vue Statistiques est ouverte dans le test JavaFX. |
| 17 | Collections Java Map, List et Set | Conforme par inspection et exécution des parcours associés. `CabinetDao` charge les maps et l’agenda. `Csv.importer` utilise un `HashSet` pour rejeter les identifiants répétés. |
| 18 | Streams filter, sorted, groupingBy et counting | Conforme par inspection et tests. `AgendaService.filtrer` applique les filtres et le tri par début. `statistiques` groupe et compte par praticien et statut. |
| 19 | Transactions pour les demandes concurrentes | Conforme. `Base.transaction` synchronise les écritures du serveur et gère commit et rollback. Les deux moteurs acceptent un seul gagnant lors du test concurrent. |
| 20 | Export et génération de l’agenda en arrière-plan, accès fichiers synchronisés | Conforme par inspection des chemins exécutés. `MedAgenda.executer` transmet les opérations à un `Task` sur un exécuteur dédié. Les accès CSV locaux sont synchronisés et l’écriture utilise un fichier temporaire avec remplacement atomique. |
| 21 | Trois fichiers CSV nommés et validation des dates, identifiants et valeurs | Conforme. `patients_demo.csv`, `praticiens.csv` et `rendezvous.csv` ont été lus par les tests. Une date impossible est rapportée avec son numéro de ligne et annule aussi les insertions précédentes. |
| 22 | JDBC, clés étrangères et unicité du créneau confirmé | Conforme. JDBC a été exécuté sur H2 et MySQL. Un doublon direct est rejeté par H2. MySQL a chargé cinq clés étrangères. Des insertions de contrôle ont été rejetées par la contrainte unique sur la colonne d’occupation et par une clé étrangère. |
| 23 | JavaFX · jour, semaine, recherche patient, formulaires et conflits explicites | Conforme. Les vues et formulaires ont été ouverts sur Xvfb avec le vrai serveur TCP. Le test soumet un créneau pris entre l’ouverture du formulaire et la validation. |
| 24 | Clients secrétaire et praticien reliés au serveur central par sockets | Conforme. Les clients Java et le client JavaFX ont utilisé le protocole TCP réel sur loopback. L’adresse d’écoute et l’hôte client sont paramétrables pour le réseau local. |

Les quatre scénarios minimaux de la section 6 correspondent aux lignes 12, 10, 21 et 02–04. La simulation de rappels de la section 7 est facultative et exclue du calcul.

## Constats et corrections

- Avant correction, un patient pouvait être confirmé chez deux praticiens sur des plages qui se chevauchaient. Le test de régression reproduisait le défaut. La vérification partagée couvre la réservation, le déplacement et l’import CSV dans leur transaction. Deux créneaux consécutifs restent autorisés et une annulation libère la plage.
- Avant correction, le serveur envoyait le téléphone et l’e-mail au praticien pour les rendez-vous non annulés. Le test de confidentialité reproduisait cette exposition. Le filtrage est désormais effectué côté serveur pour toutes les lignes praticien. Le secrétariat conserve les coordonnées pour son travail administratif.
- Les tests ont été étendus aux filtres cumulés, à la gestion administrative, aux trois espaces JavaFX et à l’affichage d’un conflit de réservation. La procédure de lancement du test graphique figure dans le README.

## Exécutions et intégrité des données

- **Avant correction** · JDK 21, Maven 3.8.7, Linux. Les 10 tests existants ont réussi. Les deux régressions ajoutées ont échoué sur le code d’origine pour les raisons décrites ci-dessus.
- **Après correction** · Le dernier `mvn clean verify` a compilé les 27 sources, produit `target/medagenda-1.0.0.jar` et réussi **13 tests sur 13**. Douze sont des tests TCP/H2 et un est un scénario JavaFX avec le serveur réel. Aucun échec, erreur ou test ignoré dans cette exécution.
- **H2** · Les tests utilisent des fichiers indépendants en répertoires temporaires. Le test de persistance ferme et rouvre la base, puis retrouve la fiche créée. Le test de contrainte tente une insertion en double directement via JDBC.
- **MySQL 8.0.46** · Instance temporaire sur loopback, schéma et compte dédiés, serveur lancé par Maven. Deux clients ont réellement envoyé une réservation simultanée. Une seule ligne a été enregistrée. Un import CSV en erreur a laissé zéro ligne parmi les identifiants testés. Après redémarrage du processus serveur, la fiche créée a été relue via TCP. Les requêtes d’intégrité ont compté zéro créneau confirmé en état incohérent et zéro créneau avec deux confirmations.
- **JavaFX** · La commande `mvn javafx:run` a ouvert une vraie fenêtre MedAgenda sur Xvfb. Le test automatisé utilise le client de production avec les trois comptes et le serveur TCP d’origine.

## Limites

Le protocole client-serveur TCP est en clair et ce livrable est prévu pour des données fictives sur un réseau de développement. Les exécutions ont eu lieu sur une machine Linux. Le dialogue natif de sélection des fichiers, le déploiement sur deux postes physiques et Windows ou macOS restent hors de la vérification d’exécution. L’import et l’export ont été vérifiés sur le vrai serveur avec les fichiers CSV du projet.
