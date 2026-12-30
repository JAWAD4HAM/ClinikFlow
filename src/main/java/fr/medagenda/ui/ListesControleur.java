package fr.medagenda.ui;

import fr.medagenda.model.EtatCreneau;
import fr.medagenda.model.Role;
import fr.medagenda.network.Action;
import javafx.beans.binding.Bindings;
import javafx.scene.Parent;
import javafx.scene.chart.BarChart;
import javafx.scene.chart.NumberAxis;
import javafx.scene.chart.XYChart;
import javafx.scene.control.*;
import javafx.scene.layout.FlowPane;
import javafx.scene.layout.VBox;
import javafx.scene.layout.HBox;
import javafx.scene.layout.Priority;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;

import static fr.medagenda.ui.AgendaControleur.requis;
import static fr.medagenda.ui.Vue.*;

final class ListesControleur {
    private static final List<Choix> JOURS = Arrays.stream(DayOfWeek.values())
            .map(j -> new Choix(j.name(), jour(j.name()))).toList();
    private static final List<Choix> ROLES = Arrays.stream(Role.values())
            .map(r -> new Choix(r.name(), r.toString())).toList();
    private static final List<Choix> ETATS = List.of(new Choix("DISPONIBLE", "Disponible"), new Choix("INDISPONIBLE", "Indisponible"));
    private final Espace espace;

    ListesControleur(Espace espace) { this.espace = espace; }

    private final class Liste {
        private final Vue vue = Vue.ouvrir("liste");
        private final TableView<List<String>> table = vue.noeud("table");
        private final FlowPane filtres = vue.noeud("filtres");
        private final FlowPane actions = vue.noeud("actions");

        Liste(String titre, String messageVide) {
            vue.<Label>noeud("section").setText(titre);
            configurerTable(table, titre, messageVide);
            filtres.managedProperty().bind(filtres.visibleProperty());
            filtres.visibleProperty().bind(Bindings.isNotEmpty(filtres.getChildren()));
            filtres.setRowValignment(javafx.geometry.VPos.BOTTOM);
        }

        void colonne(String titre, int index, int largeur) {
            Vue.colonne(table, titre, largeur, l -> l.get(index));
        }

        void charger(Action action, String... arguments) {
            espace.requete(action, lignes -> remplir(table, vue.noeud("compteur"), lignes), arguments);
        }

        void action(String nom, String style, Runnable clic) {
            actions.getChildren().add(bouton(nom, style, clic));
        }

        void selection(String nom, String style, Consumer<List<String>> clic) {
            var bouton = bouton(nom, style, () -> clic.accept(table.getSelectionModel().getSelectedItem()));
            bouton.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
            actions.getChildren().add(bouton);
        }
    }

    Parent patients() {
        Liste liste = new Liste("Fiches patients", "Aucun patient ne correspond à la recherche.");
        liste.colonne("N°", 0, 55);
        liste.colonne("Nom", 1, 215);
        liste.colonne("Téléphone", 2, 155);
        liste.colonne("E-mail", 3, 260);
        TextField recherche = texte("");
        recherche.setPromptText("Nom ou identifiant");
        Runnable actualiser = () -> liste.charger(Action.PATIENTS, recherche.getText());
        recherche.setOnAction(e -> actualiser.run());
        liste.filtres.getChildren().addAll(champ("Rechercher un patient", recherche), bouton("Rechercher", "", actualiser));
        liste.action("+  Nouveau patient", "primaire", () -> patient(null, actualiser));
        liste.selection("Modifier", "", ligne -> patient(ligne, actualiser));
        actualiser.run();
        return liste.vue.racine();
    }

    private void patient(List<String> l, Runnable actualiser) {
        TextField nom = texte(cellule(l, 1));
        TextField telephone = texte(cellule(l, 2));
        TextField courriel = texte(cellule(l, 3));
        Formulaire.afficher(espace, l == null ? "Nouveau patient" : "Modifier le patient",
                "Enregistrer", Action.PATIENT_ENREGISTRER, "Fiche patient enregistrée.",
                () -> new String[]{cellule(l, 0), nom.getText(), telephone.getText(), courriel.getText()}, actualiser,
                champ("Nom", nom), champ("Téléphone", telephone), champ("E-mail", courriel));
    }

    Parent praticiens() {
        Liste liste = new Liste("Équipe du cabinet", "Aucun praticien enregistré.");
        liste.colonne("N°", 0, 55);
        var nom = colonne(liste.table, "Nom", 245, l -> l.get(1));
        nom.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean vide) {
                super.updateItem(item, vide);
                setText(vide ? null : item);
                setGraphic(vide ? null : Annuaire.portrait(item, 40));
            }
        });
        liste.colonne("Spécialité", 2, 190);
        colonne(liste.table, "Contact professionnel", 310, l -> Annuaire.coordonnees(l.get(1)));
        Runnable actualiser = () -> liste.charger(Action.PRATICIENS);
        liste.action("+  Nouveau praticien", "primaire", () -> praticien(null, actualiser));
        liste.selection("Modifier", "", ligne -> praticien(ligne, actualiser));
        liste.action("Actualiser", "", actualiser);
        actualiser.run();
        return liste.vue.racine();
    }

    private void praticien(List<String> l, Runnable actualiser) {
        TextField nom = texte(cellule(l, 1));
        TextField specialite = texte(cellule(l, 2));
        Formulaire.afficher(espace, l == null ? "Nouveau praticien" : "Modifier le praticien",
                "Enregistrer", Action.PRATICIEN_ENREGISTRER, "Praticien enregistré.",
                () -> new String[]{cellule(l, 0), nom.getText(), specialite.getText()}, actualiser,
                champ("Nom", nom), champ("Spécialité", specialite));
    }

    Parent comptes() {
        Liste liste = new Liste("Comptes utilisateurs", "Aucun compte enregistré.");
        liste.colonne("Identifiant", 1, 170);
        colonne(liste.table, "Rôle", 148, l -> Role.valueOf(l.get(2)).toString());
        colonne(liste.table, "N° du praticien", 125, l -> l.get(3).isEmpty() ? "—" : l.get(3));
        colonne(liste.table, "Accès", 110, l -> Boolean.parseBoolean(l.get(4)) ? "Actif" : "Désactivé");
        Runnable actualiser = () -> liste.charger(Action.COMPTES);
        liste.action("+  Nouveau compte", "primaire", () -> compte(null, actualiser));
        liste.selection("Modifier", "", ligne -> compte(ligne, actualiser));
        liste.action("Actualiser", "", actualiser);
        actualiser.run();
        return liste.vue.racine();
    }

    private void compte(List<String> l, Runnable actualiser) {
        espace.requete(Action.PRATICIENS, lignes -> {
            TextField identifiant = texte(cellule(l, 1));
            PasswordField secret = new PasswordField();
            ComboBox<Choix> role = choix(ROLES, l == null ? Role.SECRETAIRE.name() : l.get(2));
            ComboBox<Choix> praticien = choix(options(lignes, "Choisir un praticien"), cellule(l, 3));
            VBox lien = champ("Praticien associé", praticien);
            lien.visibleProperty().bind(Bindings.createBooleanBinding(
                    () -> valeur(role).equals(Role.PRATICIEN.name()), role.valueProperty()));
            lien.managedProperty().bind(lien.visibleProperty());
            CheckBox actif = new CheckBox("Autoriser la connexion");
            actif.setSelected(l == null || Boolean.parseBoolean(l.get(4)));
            Formulaire.afficher(espace, l == null ? "Nouveau compte" : "Modifier le compte", "Enregistrer",
                    Action.COMPTE_ENREGISTRER, "Compte enregistré.", () -> new String[]{cellule(l, 0), identifiant.getText(),
                    secret.getText(), valeur(role), lien.isVisible() ? valeur(praticien) : "", Boolean.toString(actif.isSelected())},
                    actualiser, champ("Identifiant", identifiant), champ(l == null ? "Mot de passe (8 caractères minimum)"
                            : "Nouveau mot de passe (facultatif)", secret), champ("Rôle", role), lien, new VBox(actif));
        });
    }

    Parent horaires() {
        Liste liste = new Liste("Horaires de travail", "Aucun horaire défini.");
        liste.colonne("Praticien", 2, 210);
        colonne(liste.table, "Jour", 120, l -> jour(l.get(3)));
        liste.colonne("Début", 4, 100);
        liste.colonne("Fin", 5, 100);
        Runnable actualiser = () -> liste.charger(Action.HORAIRES);
        liste.action("+  Nouvel horaire", "primaire", () -> horaire(null, actualiser));
        liste.selection("Modifier", "", l -> horaire(l, actualiser));
        liste.selection("Supprimer", "danger", l -> {
            if (espace.confirmer("Supprimer l’horaire", l.get(2) + " · " + jour(l.get(3)) + " · " + l.get(4)
                    + "–" + l.get(5), "Supprimer")) {
                espace.mutation(Action.HORAIRE_SUPPRIMER, "Horaire supprimé.", actualiser, l.getFirst());
            }
        });
        actualiser.run();
        return liste.vue.racine();
    }

    private void horaire(List<String> l, Runnable actualiser) {
        espace.requete(Action.PRATICIENS, lignes -> {
            ComboBox<Choix> praticien = choix(options(lignes, null), cellule(l, 1));
            praticien.setPromptText("Sélectionner un praticien");
            ComboBox<Choix> jour = choix(JOURS, l == null ? DayOfWeek.MONDAY.name() : l.get(3));
            TextField debut = texte(l == null ? "08:00" : l.get(4));
            TextField fin = texte(l == null ? "17:00" : l.get(5));
            Formulaire.afficher(espace, l == null ? "Nouvel horaire" : "Modifier l’horaire", "Enregistrer",
                    Action.HORAIRE_ENREGISTRER, "Horaire enregistré.",
                    () -> new String[]{cellule(l, 0), requis(valeur(praticien), "Choisissez un praticien."), valeur(jour),
                            debut.getText(), fin.getText()}, actualiser, champ("Praticien", praticien), champ("Jour", jour),
                    champ("Début (HH:mm)", debut), champ("Fin (HH:mm)", fin));
        });
    }

    Parent creneaux() {
        boolean admin = espace.client.role() == Role.ADMINISTRATEUR;
        Liste liste = new Liste(admin ? "Créneaux du cabinet" : "Créneaux disponibles", "Aucun créneau sur cette période.");
        liste.colonne("Praticien", 2, 220);
        colonne(liste.table, "Date", 124, l -> LocalDateTime.parse(l.get(3)).format(DATE));
        colonne(liste.table, "Horaire", 125, l -> AgendaControleur.plage(l, 3, 4));
        etat(liste.table, "État", 5, EtatCreneau.class);
        DatePicker du = calendrier(LocalDate.now());
        DatePicker au = calendrier(LocalDate.now().plusDays(13));
        ComboBox<Choix> praticien = choix(List.of(new Choix("", "Tous les praticiens")), "");
        praticien.setPrefWidth(170);
        Runnable actualiser = () -> liste.charger(Action.CRENEAUX, du.getValue().toString(), au.getValue().toString(),
                valeur(praticien));
        liste.filtres.getChildren().addAll(champ("Du", du), champ("Au", au), champ("Praticien", praticien),
                bouton("Filtrer", "", actualiser));
        if (admin) {
            liste.action("+  Nouveau créneau", "primaire", () -> creneau(praticien.getItems().stream()
                    .filter(p -> !p.valeur().isEmpty()).toList(), valeur(praticien), du.getValue(), actualiser));
            var changer = bouton("Changer la disponibilité", "", () -> {
                var l = liste.table.getSelectionModel().getSelectedItem();
                ComboBox<Choix> etat = choix(ETATS, l.get(5));
                Formulaire.afficher(espace, "Disponibilité du créneau", "Enregistrer", Action.CRENEAU_ETAT,
                        "Disponibilité mise à jour.", () -> new String[]{l.getFirst(), valeur(etat)},
                        actualiser, champ("État", etat));
            });
            changer.disableProperty().bind(Bindings.createBooleanBinding(() -> {
                var l = liste.table.getSelectionModel().getSelectedItem();
                return l == null || l.get(5).equals(EtatCreneau.RESERVE.name());
            }, liste.table.getSelectionModel().selectedItemProperty()));
            liste.actions.getChildren().add(changer);
        } else {
            liste.selection("Réserver ce créneau", "primaire", l -> AgendaControleur.ouvrirReservation(espace, null, l,
                    LocalDateTime.parse(l.get(3)).toLocalDate(), actualiser));
        }
        espace.requete(Action.PRATICIENS, lignes -> {
            praticien.getItems().setAll(options(lignes, "Tous les praticiens"));
            selectionner(praticien, "");
            actualiser.run();
        });
        return liste.vue.racine();
    }

    private void creneau(List<Choix> praticiens, String selection, LocalDate jour, Runnable actualiser) {
        ComboBox<Choix> praticien = choix(praticiens, selection);
        praticien.setPromptText("Sélectionner un praticien");
        DatePicker date = calendrier(jour);
        TextField debut = texte("09:00");
        TextField fin = texte("09:30");
        ComboBox<Choix> etat = choix(ETATS, EtatCreneau.DISPONIBLE.name());
        Formulaire.afficher(espace, "Nouveau créneau", "Créer", Action.CRENEAU_CREER, "Créneau créé.",
                () -> new String[]{requis(valeur(praticien), "Choisissez un praticien."), date.getValue().toString(),
                debut.getText(), fin.getText(), valeur(etat)}, actualiser, champ("Praticien", praticien), champ("Date", date),
                champ("Début (HH:mm)", debut), champ("Fin (HH:mm)", fin), champ("État", etat));
    }

    Parent statistiques() {
        Vue vue = Vue.ouvrir("statistiques");
        FlowPane filtres = vue.noeud("filtres");
        HBox indicateurs = vue.noeud("indicateurs");
        ScrollPane defilement = vue.noeud("defilementGraphique");
        Label aucun = vue.noeud("graphiqueVide");
        aucun.visibleProperty().bind(defilement.visibleProperty().not());
        aucun.managedProperty().bind(aucun.visibleProperty());
        aucun.textProperty().bind(Bindings.when(espace.application.occupe)
                .then("Chargement en cours…").otherwise("Aucun rendez-vous sur cette période."));
        defilement.managedProperty().bind(defilement.visibleProperty());
        defilement.setVisible(false);
        BarChart<Number, String> graphique = vue.noeud("graphique");
        DatePicker du = calendrier(LocalDate.now().withDayOfMonth(1));
        DatePicker au = calendrier(LocalDate.now().plusDays(6));
        String[] noms = {"Total", "Confirmés", "Annulés", "Clôturés", "Taux d’annulation"};
        Label[] valeurs = new Label[noms.length];
        for (int i = 0; i < noms.length; i++) {
            valeurs[i] = new Label("—");
            valeurs[i].getStyleClass().add("indicateur");
            var titre = new Label(noms[i]);
            titre.getStyleClass().add("description");
            var carte = new VBox(2, titre, valeurs[i]);
            HBox.setHgrow(carte, Priority.ALWAYS);
            carte.getStyleClass().add("carte");
            indicateurs.getChildren().add(carte);
        }
        Runnable actualiser = () -> espace.requete(Action.STATISTIQUES, lignes -> {
            List<String> resume = lignes.getFirst();
            for (int i = 0; i < noms.length; i++) {
                String texte = i < 4 ? resume.get(i) : String.format(Locale.FRANCE, "%.1f %%", Double.parseDouble(resume.get(i)));
                valeurs[i].setText(texte);
                valeurs[i].setAccessibleText(noms[i] + " : " + texte);
            }
            var repartition = new XYChart.Series<Number, String>();
            var repartitions = lignes.subList(1, lignes.size());
            for (var l : repartitions) {
                String nom = l.getFirst();
                if (repartitions.stream().filter(item -> item.getFirst().equals(l.getFirst())).count() > 1) {
                    nom += " (n° " + l.get(2) + ")";
                }
                int nombre = Integer.parseInt(l.get(1));
                var donnee = new XYChart.Data<Number, String>(nombre, nom);
                String libelle = nom + " : " + nombre + " rendez-vous";
                donnee.nodeProperty().addListener((obs, ancien, noeud) -> {
                    if (noeud != null) {
                        Tooltip.install(noeud, new Tooltip(libelle));
                    }
                });
                repartition.getData().add(donnee);
            }
            graphique.setAccessibleText("Nombre de rendez-vous par praticien. " + repartition.getData().stream()
                    .map(d -> d.getYValue() + " : " + d.getXValue()).collect(java.util.stream.Collectors.joining(", ")));
            graphique.setMinHeight(Math.max(150, repartitions.size() * 30 + 70));
            graphique.getData().setAll(List.of(repartition));
            defilement.setVisible(!repartitions.isEmpty());
        }, du.getValue().toString(), au.getValue().toString());
        ((NumberAxis) graphique.getXAxis()).setTickLabelFormatter(new javafx.util.StringConverter<>() {
            @Override public String toString(Number n) { return n.doubleValue() == n.longValue() ? n.toString().replace(".0", "") : ""; }
            @Override public Number fromString(String s) { return Long.parseLong(s); }
        });
        filtres.getChildren().addAll(champ("Du", du), champ("Au", au), bouton("Calculer", "primaire", actualiser));
        filtres.setRowValignment(javafx.geometry.VPos.BOTTOM);
        actualiser.run();
        return vue.racine();
    }

    private static String cellule(List<String> ligne, int index) { return ligne == null ? "" : ligne.get(index); }

    private static String jour(String nom) {
        String jour = DayOfWeek.valueOf(nom).getDisplayName(TextStyle.FULL, Locale.FRANCE);
        return Character.toUpperCase(jour.charAt(0)) + jour.substring(1);
    }
}
