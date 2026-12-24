package fr.medagenda.ui;

import fr.medagenda.model.Role;
import fr.medagenda.network.Action;
import fr.medagenda.service.Csv;
import javafx.scene.Parent;
import javafx.scene.control.Label;
import javafx.geometry.Pos;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;
import javafx.scene.layout.VBox;
import javafx.stage.FileChooser;

import java.io.File;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static fr.medagenda.ui.Vue.bouton;
import static java.nio.file.StandardCopyOption.ATOMIC_MOVE;
import static java.nio.file.StandardCopyOption.REPLACE_EXISTING;

final class FichiersControleur {
    private FichiersControleur() {}

    static Parent afficher(Espace espace) {
        Vue vue = Vue.ouvrir("fichiers");
        VBox lignes = vue.noeud("fichiers");
        List<Csv> autorises = espace.client.role() == Role.ADMINISTRATEUR
                ? List.of(Csv.PRATICIENS) : List.of(Csv.PATIENTS, Csv.AGENDA);
        for (Csv csv : autorises) {
            Label titre = new Label(csv.toString());
            titre.getStyleClass().add("section");
            Label fichier = new Label(csv.fichier());
            fichier.getStyleClass().add("description");
            var importer = bouton("Importer", "", () -> traiter(espace, csv, true));
            importer.setAccessibleText("Importer " + csv.fichier());
            var exporter = bouton("Exporter", "tonal", () -> traiter(espace, csv, false));
            exporter.setAccessibleText("Exporter " + csv.fichier());
            var libelles = new VBox(2, titre, fichier);
            HBox.setHgrow(libelles, Priority.ALWAYS);
            var carte = new HBox(8, libelles, importer, exporter);
            carte.setAlignment(Pos.CENTER_LEFT);
            carte.getStyleClass().add("carte");
            lignes.getChildren().add(carte);
        }
        return vue.racine();
    }

    private static void traiter(Espace espace, Csv csv, boolean importer) {
        var dialogue = new FileChooser();
        dialogue.setTitle((importer ? "Importer " : "Exporter ") + csv.fichier());
        dialogue.setInitialFileName(csv.fichier());
        dialogue.getExtensionFilters().add(new FileChooser.ExtensionFilter("Fichiers CSV", "*.csv"));
        File fichier = importer ? dialogue.showOpenDialog(espace.application.fenetre)
                : dialogue.showSaveDialog(espace.application.fenetre);
        if (fichier == null) {
            return;
        }
        Path chemin = fichier.toPath();
        if (importer) {
            espace.charger(() -> {
                String contenu;
                try {
                    contenu = lire(chemin);
                } catch (IOException e) {
                    throw new IllegalArgumentException("Lecture impossible. Vérifiez que le fichier est accessible et encodé en UTF-8.", e);
                }
                return espace.client.appeler(Action.CSV_IMPORTER, csv.name(), contenu);
            }, resultat -> espace.succes("Import terminé. Lignes enregistrées : " + resultat.getFirst().getFirst() + "."));
        } else {
            espace.charger(() -> {
                String contenu = espace.client.appeler(Action.CSV_EXPORTER, csv.name()).getFirst().getFirst();
                try {
                    ecrire(chemin, contenu);
                } catch (IOException e) {
                    throw new IllegalArgumentException("Export impossible. Vérifiez les droits d’écriture du dossier.", e);
                }
                return fichier.getName();
            }, nom -> espace.succes("Fichier exporté : " + nom + "."));
        }
    }

    private static synchronized String lire(Path chemin) throws IOException {
        try (var entree = Files.newInputStream(chemin)) {
            byte[] contenu = entree.readNBytes(Csv.LIMITE + 1);
            if (contenu.length > Csv.LIMITE) {
                throw new IllegalArgumentException("La taille du fichier dépasse 4 Mio.");
            }
            return StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(contenu)).toString();
        }
    }

    private static synchronized void ecrire(Path destination, String contenu) throws IOException {
        Path fichier = destination.toAbsolutePath();
        Path temporaire = Files.createTempFile(fichier.getParent(), ".medagenda-", ".csv");
        try {
            Files.writeString(temporaire, contenu, StandardCharsets.UTF_8);
            Files.move(temporaire, fichier, ATOMIC_MOVE, REPLACE_EXISTING);
        } finally {
            Files.deleteIfExists(temporaire);
        }
    }
}
