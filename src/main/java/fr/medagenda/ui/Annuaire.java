package fr.medagenda.ui;

import fr.medagenda.network.Action;
import javafx.geometry.Pos;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.scene.image.ImageView;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.HBox;
import javafx.scene.layout.VBox;
import javafx.scene.shape.Circle;

import java.util.List;
import java.util.Map;

final class Annuaire {
    // Coordonnées fictives et portraits d’illustration Unsplash, réservés aux profils de démonstration.
    private record Contact(int portrait, String email) {}

    private static final Map<String, Contact> DEMO = Map.of(
            "Dr Lina Benali", new Contact(1, "lina.benali"),
            "Dr Yassine Amrani", new Contact(2, "yassine.amrani"),
            "Dr Salma Idrissi", new Contact(3, "salma.idrissi"),
            "Dr Amal Chraïbi", new Contact(4, "amal.chraibi"),
            "Dr Karim Bennis", new Contact(5, "karim.bennis"),
            "Dr Hanae El Fassi", new Contact(6, "hanae.el.fassi"));

    static String coordonnees(String nom) {
        Contact contact = DEMO.get(nom);
        return contact == null ? "Non renseignées" : "Poste " + (100 + contact.portrait())
                + " · " + contact.email() + "@medagenda.test";
    }

    static ImageView portrait(String nom, int taille) {
        Contact contact = DEMO.get(nom);
        if (contact == null) return null;
        var fichier = Annuaire.class.getResource("portrait-" + contact.portrait() + ".jpg");
        ImageView photo = new ImageView(fichier.toExternalForm());
        photo.setFitWidth(taille);
        photo.setFitHeight(taille);
        photo.setClip(new Circle(taille / 2.0, taille / 2.0, taille / 2.0));
        photo.setAccessibleText("Portrait d’illustration");
        return photo;
    }

    static Parent afficher(Espace espace) {
        FlowPane cartes = new FlowPane(14, 14);
        cartes.setId("annuaire");
        cartes.setAlignment(Pos.TOP_CENTER);
        espace.requete(Action.PRATICIENS, lignes -> {
            for (var ligne : lignes) {
                cartes.getChildren().add(carte(ligne));
            }
        });
        return cartes;
    }

    private static HBox carte(List<String> ligne) {
        String nom = ligne.get(1);
        Label titre = new Label(nom);
        titre.getStyleClass().add("section");
        Label specialite = new Label(ligne.get(2));
        specialite.getStyleClass().add("description");
        VBox infos = new VBox(6, titre, specialite);
        HBox carte = new HBox(16);
        carte.getStyleClass().add("carte");
        carte.setAlignment(Pos.CENTER_LEFT);
        carte.setPrefWidth(370);
        carte.setMinHeight(140);
        Contact contact = DEMO.get(nom);
        if (contact == null) {
            infos.getChildren().add(new Label("Coordonnées non renseignées"));
        } else {
            carte.getChildren().add(portrait(nom, 86));
            infos.getChildren().addAll(new Label("Cabinet · Poste " + (100 + contact.portrait())),
                    new Label(contact.email() + "@medagenda.test"));
        }
        carte.getChildren().add(infos);
        return carte;
    }
}
