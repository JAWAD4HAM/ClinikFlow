package fr.medagenda.ui;

import fr.medagenda.network.Action;
import javafx.scene.Scene;
import javafx.scene.control.*;
import javafx.scene.layout.VBox;
import javafx.stage.Modality;
import javafx.stage.Stage;

import java.util.function.Supplier;

final class Formulaire {
    private Formulaire() {}

    static void afficher(Espace espace, String titre, String bouton, Action action, String confirmation,
                         Supplier<String[]> valeurs, Runnable actualiser, VBox... champs) {
        Vue vue = Vue.ouvrir("formulaire");
        Label entete = vue.noeud("titre");
        Label message = vue.noeud("message");
        VBox contenu = vue.noeud("champs");
        Button valider = vue.noeud("valider");
        Button fermer = vue.noeud("fermer");
        ProgressIndicator attente = vue.noeud("attente");
        Stage dialogue = new Stage();
        dialogue.initOwner(espace.application.fenetre);
        dialogue.initModality(Modality.WINDOW_MODAL);
        dialogue.setTitle(titre);
        dialogue.setMinWidth(415);
        dialogue.setMinHeight(230);
        Scene scene = new Scene(vue.racine(), 500, Math.min(595, 150 + 69 * champs.length));
        scene.getStylesheets().add(Vue.THEME);
        dialogue.setScene(scene);
        entete.setText(titre);
        contenu.getChildren().setAll(champs);
        valider.setText(bouton);
        var occupe = espace.application.occupe;
        contenu.disableProperty().bind(occupe);
        valider.disableProperty().bind(occupe);
        fermer.disableProperty().bind(occupe);
        attente.visibleProperty().bind(occupe);
        attente.managedProperty().bind(attente.visibleProperty());
        message.visibleProperty().bind(message.textProperty().isNotEmpty());
        message.managedProperty().bind(message.visibleProperty());
        dialogue.setOnCloseRequest(e -> {
            if (occupe.get()) {
                e.consume();
            }
        });
        fermer.setOnAction(e -> dialogue.close());
        valider.setOnAction(e -> {
            message.setText("");
            final String[] arguments;
            try {
                arguments = valeurs.get();
            } catch (IllegalArgumentException ex) {
                message.setText(ex.getMessage());
                return;
            }
            espace.application.executer(() -> espace.client.appeler(action, arguments), retour -> {
                dialogue.close();
                actualiser.run();
                espace.succes(confirmation);
            }, erreur -> {
                if (espace.sessionPerdue(erreur)) {
                    dialogue.close();
                } else {
                    message.setText(erreur.getMessage());
                }
            });
        });
        dialogue.show();
        if (champs.length > 0) {
            champs[0].getChildren().getLast().requestFocus();
        }
    }
}
