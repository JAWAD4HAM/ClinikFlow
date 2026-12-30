package fr.medagenda.ui;

import fr.medagenda.dao.Base;
import fr.medagenda.network.Client;
import fr.medagenda.network.Serveur;
import fr.medagenda.service.CabinetService;
import javafx.application.Platform;
import javafx.scene.Node;
import javafx.scene.Parent;
import javafx.scene.control.ScrollPane;
import javafx.scene.layout.FlowPane;
import javafx.scene.control.Button;
import javafx.scene.control.ComboBox;
import javafx.scene.control.DatePicker;
import javafx.scene.control.DialogPane;
import javafx.scene.control.Label;
import javafx.scene.control.TableView;
import javafx.scene.control.TextField;
import javafx.scene.control.ToggleButton;
import javafx.stage.Stage;
import javafx.stage.Window;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;

import static fr.medagenda.network.Action.CRENEAUX;
import static fr.medagenda.network.Action.RESERVER;
import static org.junit.jupiter.api.Assertions.*;

@EnabledIfEnvironmentVariable(named = "MEDAGENDA_UI_TEST", matches = "1")
class JavaFxTest {
    @TempDir Path dossier;
    private static final String CAPTURES = System.getenv("MEDAGENDA_UI_CAPTURES");

    @Test
    void lesTroisRolesOuvrentLeursVuesAvecLeVraiServeur() throws Exception {
        String port = System.getenv().getOrDefault("MEDAGENDA_SERVER_PORT", Integer.toString(Serveur.PORT));
        try (var base = new Base("jdbc:h2:file:" + dossier.resolve("interface"))) {
            var cabinet = new CabinetService(base);
            cabinet.initialiserDemo();
            try (var serveur = new Serveur(cabinet, InetAddress.getLoopbackAddress(), Integer.parseInt(port))) {
                Thread.startVirtualThread(() -> {
                    try { serveur.servir(); }
                    catch (IOException e) { throw new UncheckedIOException(e); }
                });
                Platform.startup(() -> Platform.setImplicitExit(false));
                var app = new MedAgenda();
                try {
                    fx(() -> { app.start(new Stage()); return null; });
                    verifierVue(app.fenetre, "00-connexion");
                    fx(() -> { bouton(racine(app), "Se connecter").fire(); return null; });
                    verifierVue(app.fenetre, "01-connexion-erreur");
                    connecter(app, "secretariat", "SecreDemo21!");
                    assertEquals(List.of("Agenda", "Patients", "Praticiens", "Créneaux", "Statistiques", "Fichiers CSV"), destinations(app));
                    ouvrir(app, "Praticiens");
                    assertNotNull(fx(() -> racine(app).lookup("#annuaire")));
                    ouvrir(app, "Agenda");
                    assertTrue(fx(() -> bouton(racine(app), "Déplacer").isDisabled()));
                    verifierVue(app.fenetre, "02-secretariat-jour");
                    fx(() -> { ((ToggleButton) racine(app).lookup("#semaine")).fire(); return null; });
                    attendre(app);
                    assertTrue(fx(() -> racine(app).lookup("#jours").isVisible()));
                    verifierVue(app.fenetre, "03-secretariat-semaine");
                    verifierFenetre(app);
                    ouvrir(app, "Patients");
                    verifierVue(app.fenetre, "04-patients");
                    assertEquals(5, fx(() -> ((TableView<?>) racine(app).lookup("#table")).getItems().size()));
                    fx(() -> { bouton(racine(app), "+  Nouveau patient").fire(); return null; });
                    verifierFormulaire(app, "05-patient-nouveau");
                    fx(() -> {
                        Stage formulaire = formulaire(app);
                        var vue = formulaire.getScene().getRoot();
                        bouton(vue, "Enregistrer").fire();
                        return null;
                    });
                    attendre(app);
                    verifierFormulaire(app, "06-patient-erreur");
                    fx(() -> {
                        Stage formulaire = formulaire(app);
                        assertFalse(((Label) formulaire.getScene().getRoot().lookup("#message")).getText().isBlank());
                        formulaire.close();
                        return null;
                    });
                    creerCaptureModifier(app, "Modifier", "07-patient-modifier");
                    fx(() -> {
                        var filtre = (TextField) racine(app).lookup("#filtres .text-field");
                        filtre.setText("Aucun résultat attendu");
                        bouton(racine(app), "Rechercher").fire();
                        return null;
                    });
                    attendre(app);
                    assertEquals(0, fx(() -> ((TableView<?>) racine(app).lookup("#table")).getItems().size()));
                    verifierVue(app.fenetre, "07-patients-vide");
                    ouvrir(app, "Créneaux");
                    verifierVue(app.fenetre, "08-creneaux-secretariat");
                    creerCaptureModifier(app, "Réserver ce créneau", "09-creneau-reserver");
                    try (var autre = new Client("127.0.0.1", serveur.port(), "secretariat", "SecreDemo21!")) {
                        var creneau = autre.appeler(CRENEAUX, "", "", "").getFirst();
                        ouvrir(app, "Agenda");
                        fx(() -> {
                            ((DatePicker) racine(app).lookup("#date")).setValue(LocalDateTime.parse(creneau.get(3)).toLocalDate());
                            return null;
                        });
                        attendre(app);
                        fx(() -> { bouton(racine(app), "+  Nouveau rendez-vous").fire(); return null; });
                        attendre(app);
                        var reservation = fx(() -> formulaire(app));
                        verifierFormulaire(app, "10-rendez-vous-nouveau");
                        fx(() -> {
                            choisir(reservation.getScene().getRoot(), "Patient", "1");
                            choisir(reservation.getScene().getRoot(), "Créneau disponible", creneau.getFirst());
                            var motif = reservation.getScene().getRoot().lookupAll(".text-field").stream()
                                    .filter(n -> "Motif administratif".equals(n.getAccessibleText()))
                                    .map(TextField.class::cast).findFirst().orElseThrow();
                            motif.setText("Conflit simulé");
                            return null;
                        });
                        autre.appeler(RESERVER, "2", creneau.getFirst(), "Second client");
                        fx(() -> { bouton(reservation.getScene().getRoot(), "Réserver").fire(); return null; });
                        attendre(app);
                        assertTrue(fx(() -> ((Label) reservation.getScene().getRoot().lookup("#message")).getText()
                                .contains("n’est plus disponible")));
                        verifierFormulaire(app, "11-rendez-vous-conflit");
                        fx(() -> { reservation.close(); return null; });
                        ouvrir(app, "Patients");
                        ouvrir(app, "Agenda");
                        ouvrirJourOuvre(app);
                        creerCaptureModifier(app, "Déplacer", "12-rendez-vous-deplacer");
                        confirmer(app, "Annuler le rendez-vous", "13-rendez-vous-annuler", false);
                    }
                    ouvrir(app, "Statistiques");
                    verifierVue(app.fenetre, "14-statistiques");
                    ouvrir(app, "Fichiers CSV");
                    verifierVue(app.fenetre, "15-csv-secretariat");
                    assertNotNull(fx(() -> bouton(racine(app), "Exporter rendezvous.csv")));
                    deconnecter(app);

                    connecter(app, "lina.benali", "LinaDemo27!");
                    assertNotNull(fx(() -> ((Label) racine(app).lookup("#compte")).getGraphic()));
                    assertEquals(List.of("Agenda"), destinations(app));
                    ouvrirJourOuvre(app);
                    verifierVue(app.fenetre, "16-praticien-jour");
                    fx(() -> { ((ToggleButton) racine(app).lookup("#semaine")).fire(); return null; });
                    attendre(app);
                    verifierVue(app.fenetre, "17-praticien-semaine");
                    fx(() -> {
                        var table = (javafx.scene.control.TableView<?>) racine(app).lookup("#table");
                        table.getSelectionModel().selectFirst();
                        var menu = (javafx.scene.control.MenuButton) racine(app).lookup("#changerStatut");
                        assertEquals(List.of("Confirmé", "Annulé", "Clôturé"),
                                menu.getItems().stream().map(item -> item.getText()).toList());
                        return null;
                    });
                    deconnecter(app);

                    connecter(app, "admin", "AdminDemo21!");
                    assertEquals(List.of("Praticiens", "Horaires", "Créneaux", "Comptes", "Fichiers CSV"), destinations(app));
                    verifierVue(app.fenetre, "19-praticiens");
                    creerCaptureModifier(app, "+  Nouveau praticien", "20-praticien-nouveau");
                    creerCaptureModifier(app, "Modifier", "21-praticien-modifier");
                    ouvrir(app, "Horaires");
                    verifierVue(app.fenetre, "22-horaires");
                    creerCaptureModifier(app, "+  Nouvel horaire", "23-horaire-nouveau");
                    creerCaptureModifier(app, "Modifier", "24-horaire-modifier");
                    confirmer(app, "Supprimer", "25-horaire-supprimer", false);
                    assertEquals(15, fx(() -> ((TableView<?>) racine(app).lookup("#table")).getItems().size()));
                    ouvrir(app, "Créneaux");
                    verifierVue(app.fenetre, "26-creneaux-admin");
                    creerCaptureModifier(app, "+  Nouveau créneau", "27-creneau-nouveau");
                    creerCaptureModifier(app, "Changer la disponibilité", "28-creneau-disponibilite");
                    ouvrir(app, "Comptes");
                    verifierVue(app.fenetre, "29-comptes");
                    creerCaptureModifier(app, "+  Nouveau compte", "30-compte-nouveau");
                    creerCaptureModifier(app, "Modifier", "31-compte-modifier");
                    fx(() -> { bouton(racine(app), "+  Nouveau compte").fire(); return null; });
                    attendre(app);
                    fx(() -> { choisir(formulaire(app).getScene().getRoot(), "Rôle", "PRATICIEN"); return null; });
                    assertTrue(fx(() -> formulaire(app).getScene().getRoot().lookupAll(".combo-box").stream()
                            .anyMatch(n -> "Praticien associé".equals(n.getAccessibleText()) && n.getParent().isManaged())));
                    verifierFormulaire(app, "32-compte-lien-praticien");
                    fx(() -> { formulaire(app).close(); return null; });
                    assertEquals(4, fx(() -> ((TableView<?>) racine(app).lookup("#table")).getItems().size()));
                    ouvrir(app, "Fichiers CSV");
                    assertNotNull(fx(() -> bouton(racine(app), "Exporter praticiens.csv")));
                    verifierVue(app.fenetre, "33-csv-admin");
                } finally {
                    fx(() -> { app.stop(); app.fenetre.close(); return null; });
                    Platform.exit();
                }
            }
        }
    }

    private static void ouvrirJourOuvre(MedAgenda app) throws Exception {
        var jour = LocalDate.now();
        if (jour.getDayOfWeek().getValue() > 5) jour = jour.with(TemporalAdjusters.next(DayOfWeek.MONDAY));
        LocalDate date = jour;
        fx(() -> { ((DatePicker) racine(app).lookup("#date")).setValue(date); return null; });
        attendre(app);
    }

    private static void verifierVue(Stage stage, String nom) throws Exception {
        for (int largeur : List.of(720, 900, 1320)) {
            redimensionner(stage, largeur, largeur == 720 ? 510 : 780);
            fx(() -> {
                Parent vue = stage.getScene().getRoot();
                vue.applyCss();
                vue.layout();
                capturer(stage, nom + "-" + largeur);
                if (vue.lookup("#connecter") != null) verifierDispositionConnexion(vue, nom);
                var table = (TableView<?>) vue.lookup("#table");
                if (table != null) {
                    assertTrue(table.getHeight() >= 116, nom);
                    assertTrue(table.getColumns().stream().mapToDouble(c -> c.getWidth()).sum() <= table.getWidth() + 1, nom);
                }
                for (String id : List.of("#filtres", "#actions")) {
                    if (vue.lookup(id) instanceof FlowPane barre && barre.isManaged()) {
                        for (Node action : barre.getChildren()) {
                            verifierDans(action, barre, nom);
                        }
                    }
                }
                for (String id : List.of("#deconnecter", "#actions", "#connecter", "#filtres")) {
                    var noeud = vue.lookup(id);
                    if (noeud != null && noeud.isManaged()) verifierDans(noeud, vue, nom);
                }
                return null;
            });
        }
    }

    private static void verifierDispositionConnexion(Parent vue, String nom) {
        var photo = vue.lookup("#photoConnexion").getBoundsInParent();
        var panneau = vue.lookup("#panneauConnexion").getBoundsInParent();
        var fenetre = vue.getLayoutBounds();
        assertEquals(0, photo.getMinX(), 1, nom);
        assertEquals(photo.getMaxX(), panneau.getMinX(), 1, nom);
        assertEquals(fenetre.getWidth(), panneau.getMaxX(), 1, nom);
        assertEquals(fenetre.getWidth() / 2, photo.getWidth(), fenetre.getWidth() * 0.05, nom);
        for (var zone : List.of(photo, panneau)) {
            assertEquals(0, zone.getMinY(), 1, nom);
            assertEquals(fenetre.getHeight(), zone.getMaxY(), 1, nom);
        }
        for (String id : List.of("#identifiant", "#secret", "#message")) {
            var noeud = vue.lookup(id);
            if (noeud.isManaged()) verifierDans(noeud, vue, nom);
        }
    }

    private static void verifierDans(Node noeud, Parent parent, String nom) {
        var contenu = noeud.localToScene(noeud.getLayoutBounds());
        var limites = parent.localToScene(parent.getLayoutBounds());
        assertTrue(contenu.getMinX() >= limites.getMinX() - 1 && contenu.getMinY() >= limites.getMinY() - 1
                && contenu.getMaxX() <= limites.getMaxX() + 1 && contenu.getMaxY() <= limites.getMaxY() + 1,
                () -> nom + " " + noeud + " " + contenu + " hors de " + limites);
    }

    private static void redimensionner(Stage stage, double largeur, double hauteur) throws Exception {
        for (int i = 0; i < 5; i++) {
            fx(() -> {
                stage.setX(8);
                stage.setY(38);
                stage.setWidth(largeur);
                stage.setHeight(hauteur);
                return null;
            });
            Thread.sleep(180);
            if (fx(() -> Math.abs(stage.getWidth() - largeur) <= 2 && Math.abs(stage.getHeight() - hauteur) <= 2)) return;
        }
        assertEquals(largeur, fx(stage::getWidth), 2.0);
        assertEquals(hauteur, fx(stage::getHeight), 2.0);
    }

    private static void verifierFenetre(MedAgenda app) throws Exception {
        Stage stage = app.fenetre;
        fx(() -> { stage.setMaximized(true); return null; });
        Thread.sleep(400);
        assertTrue(fx(stage::isMaximized));
        assertTrue(fx(stage::getWidth) > 1320);
        fx(() -> { capturer(stage, "03-secretariat-semaine-maximisee"); stage.setIconified(true); return null; });
        Thread.sleep(400);
        assertTrue(fx(stage::isIconified));
        fx(() -> { stage.setIconified(false); return null; });
        Thread.sleep(400);
        assertFalse(fx(stage::isIconified));
        fx(() -> { stage.setMaximized(false); return null; });
        Thread.sleep(400);
        assertFalse(fx(stage::isMaximized));
        assertTrue(fx(() -> racine(app).lookup("#jours").isVisible()));
        redimensionner(stage, 720, 510);
    }

    private static void creerCaptureModifier(MedAgenda app, String action, String nom) throws Exception {
        if (!action.startsWith("+")) selectionnerLigne(app, action);
        fx(() -> { bouton(racine(app), action).fire(); return null; });
        attendre(app);
        verifierFormulaire(app, nom);
        fx(() -> { formulaire(app).close(); return null; });
    }

    private static void selectionnerLigne(MedAgenda app, String action) throws Exception {
        fx(() -> {
            var table = (TableView<?>) racine(app).lookup("#table");
            var bouton = bouton(racine(app), action);
            for (int i = 0; i < table.getItems().size(); i++) {
                table.getSelectionModel().select(i);
                if (!bouton.isDisabled()) return null;
            }
            fail("Aucune ligne pour l’action " + action);
            return null;
        });
    }

    private static void confirmer(MedAgenda app, String action, String nom, boolean confirmer) throws Exception {
        selectionnerLigne(app, action);
        Platform.runLater(() -> bouton(racine(app), action).fire());
        fx(() -> {
            Stage dialogue = formulaire(app);
            var panneau = (DialogPane) dialogue.getScene().getRoot();
            var message = (Label) panneau.getContent();
            assertTrue(message.isWrapText());
            assertTrue(message.getHeight() + 1 >= message.prefHeight(message.getWidth()), nom);
            verifierDans(message, panneau, nom);
            capturer(dialogue, nom);
            bouton(dialogue.getScene().getRoot(), confirmer ? action : "Retour").fire();
            return null;
        });
        attendre(app);
    }

    private static void verifierFormulaire(MedAgenda app, String nom) throws Exception {
        fx(() -> {
            var dialogue = formulaire(app);
            var vue = dialogue.getScene().getRoot();
            vue.applyCss();
            vue.layout();
            verifierDans(vue.lookup("#valider"), vue, nom);
            verifierDans(vue.lookup("#fermer"), vue, nom);
            capturer(dialogue, nom);
            dialogue.setWidth(dialogue.getMinWidth());
            dialogue.setHeight(dialogue.getMinHeight());
            return null;
        });
        Thread.sleep(150);
        fx(() -> {
            var dialogue = formulaire(app);
            var vue = dialogue.getScene().getRoot();
            vue.applyCss();
            vue.layout();
            verifierDans(vue.lookup("#valider"), vue, nom);
            verifierDans(vue.lookup("#fermer"), vue, nom);
            var defilement = (ScrollPane) vue.lookup("#defilement");
            if (defilement.getContent().getLayoutBounds().getHeight() > defilement.getViewportBounds().getHeight()) {
                defilement.setVvalue(1);
                vue.layout();
                var champs = (Parent) vue.lookup("#champs");
                verifierDans(champs.getChildrenUnmodifiable().stream().filter(Node::isManaged).toList().getLast(),
                        (Parent) defilement.lookup(".viewport"), nom);
            }
            return null;
        });
    }

    private static void capturer(Stage stage, String nom) throws IOException {
        if (CAPTURES == null) return;
        var image = stage.getScene().snapshot(null);
        int largeur = (int) image.getWidth(), hauteur = (int) image.getHeight();
        int[] pixels = new int[largeur * hauteur];
        image.getPixelReader().getPixels(0, 0, largeur, hauteur, javafx.scene.image.PixelFormat.getIntArgbInstance(),
                pixels, 0, largeur);
        var png = new java.awt.image.BufferedImage(largeur, hauteur, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        png.setRGB(0, 0, largeur, hauteur, pixels, 0, largeur);
        Files.createDirectories(Path.of(CAPTURES));
        javax.imageio.ImageIO.write(png, "png", Path.of(CAPTURES, nom + ".png").toFile());
    }

    private static Stage formulaire(MedAgenda app) {
        return Window.getWindows().stream().filter(w -> w instanceof Stage s && s.getOwner() == app.fenetre)
                .map(Stage.class::cast).findFirst().orElseThrow();
    }

    private static void choisir(Parent vue, String nom, String id) {
        var liste = vue.lookupAll(".combo-box").stream().filter(n -> nom.equals(n.getAccessibleText()))
                .map(n -> (ComboBox<?>) n).findFirst().orElseThrow();
        for (int i = 0; i < liste.getItems().size(); i++) {
            if (liste.getItems().get(i) instanceof Vue.Choix choix && choix.valeur().equals(id)) {
                liste.getSelectionModel().select(i);
                return;
            }
        }
        fail("Choix indisponible dans " + nom);
    }

    private static Parent racine(MedAgenda app) { return app.fenetre.getScene().getRoot(); }

    private static Button bouton(Parent vue, String nom) {
        return vue.lookupAll(".button").stream().filter(Button.class::isInstance).map(Button.class::cast)
                .filter(b -> nom.equals(b.getText()) || nom.equals(b.getAccessibleText())).findFirst().orElseThrow();
    }

    private static List<String> destinations(MedAgenda app) throws Exception {
        return fx(() -> ((Parent) racine(app).lookup("#navigation")).getChildrenUnmodifiable().stream()
                .map(Node::getAccessibleText).toList());
    }

    private static void ouvrir(MedAgenda app, String nom) throws Exception {
        fx(() -> {
            var navigation = (Parent) racine(app).lookup("#navigation");
            var destination = navigation.getChildrenUnmodifiable().stream().filter(n -> nom.equals(n.getAccessibleText()))
                    .map(ToggleButton.class::cast).findFirst().orElseThrow();
            if (!destination.isSelected()) destination.fire();
            return null;
        });
        attendre(app);
        assertEquals(nom, fx(() -> ((Label) racine(app).lookup("#titre")).getText()));
    }

    private static void connecter(MedAgenda app, String login, String motDePasse) throws Exception {
        fx(() -> {
            ((TextField) racine(app).lookup("#identifiant")).setText(login);
            ((TextField) racine(app).lookup("#secret")).setText(motDePasse);
            ((Button) racine(app).lookup("#connecter")).fire();
            return null;
        });
        attendre(app);
        assertNotNull(fx(() -> racine(app).lookup("#navigation")), "La connexion JavaFX doit ouvrir l’espace du rôle.");
    }

    private static void deconnecter(MedAgenda app) throws Exception {
        fx(() -> { ((Button) racine(app).lookup("#deconnecter")).fire(); return null; });
    }

    private static void attendre(MedAgenda app) throws Exception {
        for (int i = 0; i < 300; i++) {
            if (!fx(() -> app.occupe.get())) return;
            Thread.sleep(50);
        }
        fail("Le client JavaFX n’a pas terminé son opération.");
    }

    private static <T> T fx(Callable<T> operation) throws Exception {
        var tache = new FutureTask<>(operation);
        Platform.runLater(tache);
        return tache.get(10, TimeUnit.SECONDS);
    }
}
