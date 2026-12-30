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
import javafx.scene.control.CheckBox;
import javafx.scene.control.ComboBox;
import java.nio.charset.StandardCharsets;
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

    @Override
    public void start(Stage stage) {
        Locale.setDefault(Locale.FRANCE);
        fenetre = stage;
        scene = new Scene(new javafx.scene.layout.StackPane(), 1080, 680);
        scene.getStylesheets().add(Vue.THEME);
        stage.setTitle("MedAgenda");
        stage.setMinWidth(720);
        stage.setMinHeight(510);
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
        Label message = vue.noeud("message");
        vue.<Label>noeud("etiquetteIdentifiant").setLabelFor(identifiant);
        vue.<Label>noeud("etiquetteSecret").setLabelFor(secret);
        Button connecter = vue.noeud("connecter");
        Parent formulaire = vue.noeud("formulaire");
        formulaire.disableProperty().bind(occupe);
        message.visibleProperty().bind(message.textProperty().isNotEmpty());
        message.managedProperty().bind(message.visibleProperty());

        message.setText(information);
        ComboBox<String> comptes = vue.noeud("comptes");
        CheckBox memoriser = vue.noeud("memoriser");
        identifiant.textProperty().addListener((obs, avant, apres) -> secret.clear());
        comptes.setOnAction(e -> {
            String login = comptes.getValue();
            if (login == null) return;
            identifiant.setText(login);
            executer(() -> trousseau("lire", login, ""), secret::setText,
                    erreur -> message.setText("Mot de passe indisponible dans le trousseau."));
        });
        Task<java.util.List<String>> liste = new Task<>() {
            @Override protected java.util.List<String> call() throws IOException {
                return trousseau("liste", "", "").lines().sorted().toList();
            }
        };
        liste.setOnSucceeded(e -> comptes.getItems().setAll(liste.getValue()));
        liste.setOnFailed(e -> comptes.setPromptText("Trousseau Linux indisponible"));
        travaux.execute(liste);

        connecter.setOnAction(e -> {
            String login = identifiant.getText().strip();
            String motDePasse = secret.getText();
            if (login.isEmpty() || motDePasse.isEmpty()) {
                message.setText("Renseignez votre identifiant et votre mot de passe.");
                (login.isEmpty() ? identifiant : secret).requestFocus();
                return;
            }
            String serveur = System.getenv().getOrDefault("MEDAGENDA_SERVER_HOST", "127.0.0.1").strip();
            String port = System.getenv().getOrDefault("MEDAGENDA_SERVER_PORT", Integer.toString(Serveur.PORT)).strip();
            final int numeroPort;
            try {
                numeroPort = Integer.parseInt(port);
                if (serveur.isEmpty() || numeroPort < 1 || numeroPort > 65535) {
                    throw new IllegalArgumentException();
                }
            } catch (IllegalArgumentException ex) {
                message.setText("Configuration réseau invalide. Vérifiez les paramètres de lancement du client.");
                return;
            }
            message.getStyleClass().removeAll("message-erreur", "avis");
            message.getStyleClass().add("description");
            message.setText("Connexion en cours…");
            boolean enregistrer = memoriser.isSelected();
            executer(() -> {
                Client nouveau = new Client(serveur, numeroPort, login, motDePasse);
                if (enregistrer) {
                    try {
                        trousseau("enregistrer", login, motDePasse);
                    } catch (IOException ex) {
                        fermer(nouveau);
                        throw new IllegalStateException("Échec de la mémorisation. Décochez la case pour continuer.");
                    }
                }
                return nouveau;
            }, nouveau -> {
                client = nouveau;
                secret.clear();
                scene.setRoot(new Espace(this, nouveau).racine());
            }, erreur -> {
                message.getStyleClass().remove("description");
                message.getStyleClass().addAll("message-erreur", "avis");
                message.setText(erreur instanceof IOException
                        ? "Serveur inaccessible. Vérifiez que le serveur est démarré et que le client est configuré."
                        : erreur.getMessage());
                secret.requestFocus();
            });
        });
        javafx.application.Platform.runLater(identifiant::requestFocus);
    }

    private static String trousseau(String action, String login, String motDePasse) throws IOException {
        String script = """
                import sys, gi
                gi.require_version("Secret", "1")
                from gi.repository import Secret as S
                schema = S.Schema.new("fr.medagenda.compte", S.SchemaFlags.NONE,
                                      {"login": S.SchemaAttributeType.STRING})
                attrs = {"login": sys.argv[2]}
                if sys.argv[1] == "liste":
                    for item in S.password_search_sync(schema, {}, S.SearchFlags.ALL, None):
                        print(item.get_attributes()["login"])
                elif sys.argv[1] == "lire":
                    password = S.password_lookup_sync(schema, attrs, None)
                    if password is None:
                        sys.exit(1)
                    sys.stdout.write(password)
                elif not S.password_store_sync(schema, attrs, S.COLLECTION_DEFAULT,
                                               "ClinikFlow - " + sys.argv[2], sys.stdin.read(), None):
                    sys.exit(1)
                """;
        Process processus = new ProcessBuilder("/usr/bin/python3", "-c", script, action, login)
                .redirectError(ProcessBuilder.Redirect.DISCARD).start();
        try (var entree = processus.getOutputStream()) {
            entree.write(motDePasse.getBytes(StandardCharsets.UTF_8));
        }
        String resultat = new String(processus.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (processus.waitFor() != 0) throw new IOException("Trousseau indisponible");
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new IOException(ex);
        }
        return resultat;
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
