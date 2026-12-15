package fr.medagenda.ui;

import fr.medagenda.network.Client;
import fr.medagenda.network.Serveur;
import javafx.application.Application;
import javafx.beans.property.BooleanProperty;
import javafx.beans.property.SimpleBooleanProperty;
import javafx.concurrent.Task;
import javafx.scene.Parent;
import javafx.scene.Scene;
import javafx.scene.control.Button;
import javafx.scene.control.Label;
import javafx.scene.control.PasswordField;
import javafx.scene.control.TextField;
import javafx.stage.Stage;

import java.io.IOException;
import java.util.Locale;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.function.Consumer;

public final class MedAgenda extends Application {
    private final java.util.concurrent.ExecutorService travaux =
            Executors.newSingleThreadExecutor(Thread.ofPlatform().daemon().factory());
    final BooleanProperty occupe = new SimpleBooleanProperty();
    Stage fenetre;
    private Scene scene;
    private Client client;
    private String adresse = "127.0.0.1";
    private String port = Integer.toString(Serveur.PORT);

    @Override
    public void start(Stage stage) {
        Locale.setDefault(Locale.FRANCE);
        fenetre = stage;
        scene = new Scene(new javafx.scene.layout.StackPane(), 1160, 760);
        scene.getStylesheets().add(Vue.THEME);
        stage.setTitle("MedAgenda");
        stage.setMinWidth(750);
        stage.setMinHeight(670);
        stage.setScene(scene);
        connexion("");
        stage.show();
    }

    void connexion(String information) {
        Client ancien = client;
        client = null;
        fermer(ancien);
        Vue vue = Vue.ouvrir("connexion");
        scene.setRoot(vue.racine());
        TextField identifiant = vue.noeud("identifiant");
        PasswordField secret = vue.noeud("secret");
        TextField hote = vue.noeud("hote");
        TextField numero = vue.noeud("port");
        Label message = vue.noeud("message");
        vue.<Label>noeud("etiquetteIdentifiant").setLabelFor(identifiant);
        vue.<Label>noeud("etiquetteSecret").setLabelFor(secret);
        vue.<Label>noeud("etiquetteHote").setLabelFor(hote);
        vue.<Label>noeud("etiquettePort").setLabelFor(numero);
        Button connecter = vue.noeud("connecter");
        Parent formulaire = vue.noeud("formulaire");
        formulaire.disableProperty().bind(occupe);
        var presentation = vue.noeud("presentation");
        presentation.visibleProperty().bind(scene.widthProperty().greaterThanOrEqualTo(850));
        presentation.managedProperty().bind(presentation.visibleProperty());
        hote.setText(adresse);
        numero.setText(port);
        message.setText(information);
        connecter.setOnAction(e -> {
            String login = identifiant.getText().strip();
            String motDePasse = secret.getText();
            adresse = hote.getText().strip();
            port = numero.getText().strip();
            if (login.isEmpty() || motDePasse.isEmpty() || adresse.isEmpty()) {
                message.setText("Renseignez l’identifiant, le mot de passe et l’adresse du serveur.");
                return;
            }
            final int numeroPort;
            try {
                numeroPort = Integer.parseInt(port);
                if (numeroPort < 1 || numeroPort > 65535) {
                    throw new NumberFormatException();
                }
            } catch (NumberFormatException ex) {
                message.setText("Saisissez un port compris entre 1 et 65 535.");
                numero.requestFocus();
                return;
            }
            String serveur = adresse;
            message.setText("Connexion en cours…");
            executer(() -> new Client(serveur, numeroPort, login, motDePasse), nouveau -> {
                client = nouveau;
                secret.clear();
                scene.setRoot(new Espace(this, nouveau).racine());
            }, erreur -> {
                message.setText(erreur instanceof IOException
                        ? "Serveur inaccessible. Vérifiez l’adresse, le port et le lancement du serveur."
                        : erreur.getMessage());
                secret.requestFocus();
            });
        });
        javafx.application.Platform.runLater(identifiant::requestFocus);
    }

    <T> void executer(Callable<T> operation, Consumer<T> succes, Consumer<Throwable> echec) {
        Task<T> tache = new Task<>() {
            @Override protected T call() throws Exception { return operation.call(); }
        };
        occupe.set(true);
        tache.setOnSucceeded(e -> {
            occupe.set(false);
            succes.accept(tache.getValue());
        });
        tache.setOnFailed(e -> {
            occupe.set(false);
            echec.accept(tache.getException());
        });
        travaux.execute(tache);
    }

    @Override
    public void stop() {
        fermer(client);
        travaux.shutdownNow();
    }

    private void fermer(Client connexion) {
        if (connexion != null) {
            try {
                connexion.close();
            } catch (IOException e) {
                System.err.println("Fermeture de la connexion : " + e.getMessage());
            }
        }
    }
}
