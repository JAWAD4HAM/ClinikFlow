package fr.medagenda.ui;

import fr.medagenda.model.Role;
import fr.medagenda.network.Action;
import fr.medagenda.network.Client;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.HBox;
import javafx.scene.layout.StackPane;


import java.io.IOException;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.function.Consumer;

final class Espace {
    private static final int SEUIL_NAVIGATION = 1020;
    private static final String AGENDA = "M2 3h20v19H2z M5 1h2v5H5z M17 1h2v5h-2z M4 8v12h16V8z M7 11h3v3H7z M14 11h3v3h-3z";
    private static final String CRENEAUX = "M3 3h18v18H3z M5 5v14h14V5z M7 7h4v4H7z M13 7h4v4h-4z M7 13h4v4H7z";
    private static final String PERSONNES = "M12 3a4 4 0 1 1 0 8 4 4 0 1 1 0-8z M4 20v-2c0-3 4-5 8-5s8 2 8 5v2z";
    private static final String HORLOGE = "M12 2a10 10 0 1 1 0 20 10 10 0 1 1 0-20z M12 4a8 8 0 1 0 0 16 8 8 0 1 0 0-16z M11 6h2v6l4 2-1 2-5-3z";
    private static final String FICHIER = "M5 2h9l5 5v15H5z M7 4v16h10V9h-5V4z M9 12h6v2H9z M9 16h6v2H9z";
    private static final String STATISTIQUES = "M3 3h2v16h16v2H3z M8 12h3v5H8z M12 8h3v9h-3z M16 4h3v13h-3z";
    private static final String COMPTES = "M5 10h14v11H5z M8 10V7a4 4 0 0 1 8 0v3h-2V7a2 2 0 0 0-4 0v3z M11 13h2v5h-2z";
    private static final String SORTIE = "M3 3h10v2H5v14h8v2H3z M14 7l6 5-6 5v-4H8v-2h6z";

    final MedAgenda application;
    final Client client;
    private final Vue vue = Vue.ouvrir("espace");
    private final ToggleGroup destinations = new ToggleGroup();
    private final Label feedback = vue.noeud("feedback");
    private final StackPane contenu = vue.noeud("contenu");
    private final Label titre = vue.noeud("titre");
    private final Label description = vue.noeud("description");

    Espace(MedAgenda application, Client client) {
        this.application = application;
        this.client = client;
        Label compte = vue.noeud("compte");
        Label role = vue.noeud("role");
        String nom = client.nomPraticien();
        compte.setText(nom.isEmpty() ? client.identifiant() : nom);
        if (!nom.isEmpty()) {
            compte.setGraphic(Annuaire.portrait(nom, 38));
            compte.setTooltip(new Tooltip(Annuaire.coordonnees(nom)));
        }
        role.setText(client.role().toString());
        if (!nom.isEmpty()) role.setText(client.identifiant());
        Button deconnecter = vue.noeud("deconnecter");
        deconnecter.setGraphic(Vue.icone(SORTIE));
        deconnecter.setTooltip(new Tooltip("Déconnexion"));
        deconnecter.setOnAction(e -> application.connexion(""));
        deconnecter.disableProperty().bind(application.occupe);
        contenu.disableProperty().bind(application.occupe);
        HBox navigation = vue.noeud("navigation");
        navigation.disableProperty().bind(application.occupe);
        HBox marqueLigne = vue.noeud("marqueLigne");
        String identite = compte.getText() + " · " + role.getText();
        marqueLigne.setAccessibleText(identite);
        Tooltip.install(marqueLigne, new Tooltip(identite));
        ProgressIndicator attente = vue.noeud("attente");
        attente.setAccessibleText("Chargement en cours");
        Label chargement = vue.noeud("chargement");
        chargement.visibleProperty().bind(application.occupe.and(feedback.textProperty().isEmpty()));
        chargement.managedProperty().bind(chargement.visibleProperty());
        var pied = vue.noeud("pied");
        pied.visibleProperty().bind(application.occupe.or(feedback.textProperty().isNotEmpty()));
        pied.managedProperty().bind(pied.visibleProperty());
        attente.visibleProperty().bind(application.occupe);
        attente.managedProperty().bind(attente.visibleProperty());
        description.visibleProperty().bind(description.textProperty().isNotEmpty());
        description.managedProperty().bind(description.visibleProperty());
        if (client.role() != Role.ADMINISTRATEUR) {
            destination("Agenda", "", AGENDA, () -> new AgendaControleur(this).racine());
        }
        if (client.role() == Role.SECRETAIRE) {
            destination("Patients", "Recherchez et mettez à jour les fiches administratives.", PERSONNES,
                    () -> new ListesControleur(this).patients());
            destination("Praticiens", "Coordonnées professionnelles de l’équipe du cabinet.", PERSONNES,
                    () -> Annuaire.afficher(this));
        }
        if (client.role() == Role.ADMINISTRATEUR) {
            destination("Praticiens", "Gérez l’équipe du cabinet.", PERSONNES,
                    () -> new ListesControleur(this).praticiens());
            destination("Horaires", "Définissez les plages de travail récurrentes.", HORLOGE,
                    () -> new ListesControleur(this).horaires());
        }
        if (client.role() != Role.PRATICIEN) {
            destination("Créneaux", client.role() == Role.ADMINISTRATEUR ? "Ajoutez des créneaux et réglez leur disponibilité."
                    : "Consultez les disponibilités pour prendre rendez-vous.", CRENEAUX,
                    () -> new ListesControleur(this).creneaux());
        }
        if (client.role() == Role.ADMINISTRATEUR) {
            destination("Comptes", "Gérez les identifiants, les rôles et les accès.", COMPTES,
                    () -> new ListesControleur(this).comptes());
        }
        if (client.role() == Role.SECRETAIRE) {
            destination("Statistiques", "Suivez l’activité et les annulations sur une période.", STATISTIQUES,
                    () -> new ListesControleur(this).statistiques());
        }
        if (client.role() != Role.PRATICIEN) {
            destination("Fichiers CSV", "Importez et exportez les données de démonstration.", FICHIER,
                    () -> FichiersControleur.afficher(this));
        }
        vue.racine().layoutBoundsProperty().addListener((obs, avant, apres) -> {
            if ((avant.getWidth() < SEUIL_NAVIGATION) != (apres.getWidth() < SEUIL_NAVIGATION)) {
                adapter(apres.getWidth() < SEUIL_NAVIGATION);
            }
        });
        adapter(application.fenetre.getScene().getWidth() < SEUIL_NAVIGATION);
        ((ToggleButton) destinations.getToggles().getFirst()).fire();
    }

    Parent racine() { return vue.racine(); }

    private void destination(String nom, String aide, String chemin, java.util.function.Supplier<Parent> ouvrir) {
        ToggleButton bouton = new ToggleButton(nom, Vue.icone(chemin));
        bouton.setAccessibleText(nom);
        bouton.setTooltip(new Tooltip(nom));
        bouton.setContentDisplay(javafx.scene.control.ContentDisplay.TOP);
        bouton.setMinWidth(javafx.scene.layout.Region.USE_PREF_SIZE);
        bouton.getStyleClass().add("destination");
        bouton.setToggleGroup(destinations);
        bouton.setOnAction(e -> {
            if (!bouton.isSelected()) {
                bouton.setSelected(true);
                return;
            }
            titre.setText(nom);
            description.setText(aide);
            feedback.setText("");
            contenu.getChildren().setAll(ouvrir.get());
        });
        HBox navigation = vue.noeud("navigation");
        navigation.getChildren().add(bouton);
    }

    private void adapter(boolean compact) {
        HBox tiroir = vue.noeud("tiroir");
        for (var racine : List.of(vue.<javafx.scene.Node>noeud("marque"), vue.<Parent>noeud("identite"))) {
            racine.setVisible(!compact);
            racine.setManaged(!compact);
        }
        var symbole = vue.<javafx.scene.Node>noeud("symbole");
        symbole.setManaged(compact);
        symbole.setVisible(compact);
        Button deconnexion = vue.noeud("deconnecter");
        deconnexion.setText(compact ? "" : "Déconnexion");
        tiroir.getStyleClass().remove("tiroir-compact");
        vue.racine().getStyleClass().remove("etroit");
        if (compact) {
            tiroir.getStyleClass().add("tiroir-compact");
            vue.racine().getStyleClass().add("etroit");
        }
    }

    void requete(Action action, Consumer<List<List<String>>> retour, String... arguments) {
        charger(() -> client.appeler(action, arguments), retour);
    }

    <T> void charger(Callable<T> travail, Consumer<T> retour) {
        feedback.setText("");
        application.executer(travail, retour, this::echec);
    }

    void mutation(Action action, String message, Runnable actualiser, String... arguments) {
        requete(action, lignes -> {
            actualiser.run();
            succes(message);
        }, arguments);
    }

    void succes(String texte) { message(texte, "message-succes"); }

    private void echec(Throwable erreur) {
        if (!sessionPerdue(erreur)) {
            message(erreur.getMessage(), "message-erreur");
        }
    }

    boolean sessionPerdue(Throwable erreur) {
        if (erreur instanceof IOException) {
            application.connexion("La connexion au serveur a été interrompue. Reconnectez-vous et vérifiez l’état de l’opération.");
            return true;
        }
        if (erreur.getMessage() != null && erreur.getMessage().startsWith("Session expirée.")) {
            application.connexion(erreur.getMessage());
            return true;
        }
        return false;
    }

    private void message(String texte, String style) {
        feedback.getStyleClass().removeAll("message-succes", "message-erreur");
        feedback.getStyleClass().add(style);
        feedback.setText(texte);
    }

    boolean confirmer(String titre, String texte, String action) {
        var valider = new ButtonType(action, ButtonBar.ButtonData.OK_DONE);
        var fermer = new ButtonType("Retour", ButtonBar.ButtonData.CANCEL_CLOSE);
        Alert alerte = new Alert(Alert.AlertType.CONFIRMATION, "", fermer, valider);
        alerte.initOwner(application.fenetre);
        alerte.setTitle("MedAgenda");
        alerte.setHeaderText(titre);
        Vue.texteAlerte(alerte, texte);
        var bouton = (Button) alerte.getDialogPane().lookupButton(valider);
        bouton.getStyleClass().add("danger");
        bouton.setDefaultButton(false);
        ((Button) alerte.getDialogPane().lookupButton(fermer)).setDefaultButton(true);
        return alerte.showAndWait().filter(valider::equals).isPresent();
    }
}
