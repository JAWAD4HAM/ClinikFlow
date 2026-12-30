package fr.medagenda.ui;

import fr.medagenda.model.Role;
import fr.medagenda.model.StatutRendezVous;
import fr.medagenda.network.Action;
import javafx.beans.binding.Bindings;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.*;

import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.TemporalAdjusters;
import java.util.List;
import java.util.Locale;

import static fr.medagenda.ui.Vue.*;

final class AgendaControleur {
    private static final DateTimeFormatter JOUR = DateTimeFormatter.ofPattern("EEEE d MMMM uuuu", Locale.FRANCE);
    private static final DateTimeFormatter JOUR_COURT = DateTimeFormatter.ofPattern("dd/MM", Locale.FRANCE);
    private static final DateTimeFormatter HEURE = DateTimeFormatter.ofPattern("HH:mm");
    private final Espace espace;
    private final Vue vue = Vue.ouvrir("agenda");
    private final DatePicker date = vue.noeud("date");
    private final ToggleButton semaine = vue.noeud("semaine");
    private final TableView<List<String>> table = vue.noeud("table");
    private final TextField patient = new TextField();
    private final ComboBox<Choix> praticien = choix(List.of(new Choix("", "Tous les praticiens")), "");
    private final ComboBox<Choix> statut = choix(List.of(new Choix("ACTIFS", "Hors annulations"),
            new Choix("TOUS", "Tous les statuts"), new Choix("CONFIRME", "Confirmés"),
            new Choix("ANNULE", "Annulés"), new Choix("CLOTURE", "Clôturés")), "ACTIFS");

    AgendaControleur(Espace espace) {
        this.espace = espace;
        boolean secretaire = espace.client.role() == Role.SECRETAIRE;
        ToggleButton jour = vue.noeud("jour");
        ToggleGroup groupe = new ToggleGroup();
        jour.setToggleGroup(groupe);
        semaine.setToggleGroup(groupe);
        jour.setSelected(true);
        configurerDate(date, LocalDate.now());
        jour.setOnAction(e -> choisirMode(jour));
        semaine.setOnAction(e -> choisirMode(semaine));
        vue.<Button>noeud("precedent").setOnAction(e -> date.setValue(date.getValue().minusDays(semaine.isSelected() ? 7 : 1)));
        vue.<Button>noeud("suivant").setOnAction(e -> date.setValue(date.getValue().plusDays(semaine.isSelected() ? 7 : 1)));
        vue.<Button>noeud("aujourdhui").setOnAction(e -> {
            if (date.getValue().equals(LocalDate.now())) {
                actualiser();
            } else {
                date.setValue(LocalDate.now());
            }
        });
        date.valueProperty().addListener((obs, ancienne, nouvelle) -> actualiser());
        configurerTable(table, "Rendez-vous", "Aucun rendez-vous pour cette période et ces filtres.");
        var horaire = colonne(table, "Date et heure", 178, l -> debut(l).format(JOUR_COURT) + " · " + plage(l, 1, 2));
        horaire.setMinWidth(143);
        horaire.setMaxWidth(166);
        horaire.setSortable(false);
        colonne(table, "Patient", 166, l -> l.get(3));
        colonne(table, "Praticien", 167, l -> l.get(4));
        colonne(table, "Motif", 173, l -> l.get(5));
        etat(table, "Statut", 6, StatutRendezVous.class);
        FlowPane filtres = vue.noeud("filtres");
        patient.setPromptText("Nom ou identifiant");
        patient.setPrefColumnCount(11);
        praticien.setPrefWidth(170);
        statut.setPrefWidth(154);
        patient.setOnAction(e -> actualiser());
        filtres.getChildren().add(champ("Patient", patient));
        if (secretaire) {
            filtres.getChildren().add(champ("Praticien", praticien));
        }
        filtres.getChildren().addAll(champ("Statut", statut), bouton("Filtrer", "", this::actualiser));
        filtres.setRowValignment(javafx.geometry.VPos.BOTTOM);
        Label detail = vue.noeud("detail");
        detail.managedProperty().bind(detail.visibleProperty());
        detail.setText("");
        detail.visibleProperty().bind(detail.textProperty().isNotEmpty());
        table.getSelectionModel().selectedItemProperty().addListener((obs, ancien, rdv) ->
                detail.setText(!secretaire || rdv == null || rdv.get(7).isEmpty() ? "" : rdv.get(3) + "  ·  " + rdv.get(7) + "  ·  " + rdv.get(8)));
        FlowPane actions = vue.noeud("actions");
        var nonConfirme = Bindings.createBooleanBinding(() -> {
            var selection = table.getSelectionModel().getSelectedItem();
            return selection == null || !selection.get(6).equals(StatutRendezVous.CONFIRME.name());
        }, table.getSelectionModel().selectedItemProperty());
        if (secretaire) {
            actions.getChildren().add(bouton("+  Nouveau rendez-vous", "primaire",
                    () -> ouvrirReservation(espace, null, null, date.getValue(), this::actualiser)));
            var deplacer = bouton("Déplacer", "", () -> ouvrirReservation(espace, selection(), null, date.getValue(), this::actualiser));
            var annuler = bouton("Annuler le rendez-vous", "danger", () -> changerStatut(Action.ANNULER,
                    "Annuler le rendez-vous", "Annuler le rendez-vous et libérer son créneau ?", "Rendez-vous annulé. Le créneau est de nouveau disponible."));
            deplacer.disableProperty().bind(nonConfirme);
            annuler.disableProperty().bind(nonConfirme);
            actions.getChildren().addAll(deplacer, annuler);
            espace.requete(Action.PRATICIENS, lignes -> {
                praticien.getItems().setAll(options(lignes, "Tous les praticiens"));
                selectionner(praticien, "");
                actualiser();
            });
        } else {
            selectionner(statut, "TOUS");
            var menu = new MenuButton("Changer le statut");
            menu.setId("changerStatut");
            menu.disableProperty().bind(table.getSelectionModel().selectedItemProperty().isNull());
            for (var etat : StatutRendezVous.values()) {
                var option = new MenuItem(etat.toString());
                option.setOnAction(e -> changerStatut(etat));
                menu.getItems().add(option);
            }
            actions.getChildren().add(menu);
            actualiser();
        }
    }

    Parent racine() { return vue.racine(); }

    private void choisirMode(ToggleButton choix) {
        if (!choix.isSelected()) {
            choix.setSelected(true);
        }
        actualiser();
    }

    private List<String> selection() { return table.getSelectionModel().getSelectedItem(); }

    private void changerStatut(StatutRendezVous etat) {
        var rdv = selection();
        if (rdv == null || rdv.get(6).equals(etat.name())) return;
        String texte = rdv.get(3) + " — " + debut(rdv).format(JOUR) + " à " + debut(rdv).format(HEURE)
                + "\n\nNouveau statut : " + etat;
        if (etat == StatutRendezVous.ANNULE) texte += "\nLe créneau sera libéré.";
        if (espace.confirmer("Changer le statut", texte, "Appliquer")) {
            espace.mutation(Action.STATUT_RENDEZ_VOUS, "Statut enregistré : " + etat,
                    this::actualiser, rdv.getFirst(), etat.name());
        }
    }

    private void changerStatut(Action action, String titre, String texte, String succes) {
        var selection = selection();
        if (espace.confirmer(titre, texte + "\n\n" + selection.get(3) + " — " + debut(selection).format(JOUR)
                + " à " + debut(selection).format(HEURE), titre)) {
            espace.mutation(action, succes, this::actualiser, selection.getFirst());
        }
    }

    private void actualiser() {
        boolean hebdomadaire = semaine.isSelected();
        LocalDate reference = date.getValue();
        LocalDate du = hebdomadaire ? reference.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) : reference;
        LocalDate au = hebdomadaire ? du.plusDays(6) : du;
        Label periode = vue.noeud("periode");
        periode.setText(hebdomadaire ? "Du " + du.format(DateTimeFormatter.ofPattern("d MMM", Locale.FRANCE)) + " au "
                + au.format(DateTimeFormatter.ofPattern("d MMM uuuu", Locale.FRANCE)) : majuscule(reference.format(JOUR)));
        HBox jours = vue.noeud("jours");
        jours.setVisible(hebdomadaire);
        jours.setManaged(hebdomadaire);
        espace.requete(Action.AGENDA, lignes -> {
            remplir(table, vue.noeud("compteur"), lignes);
            if (hebdomadaire) {
                jours.getChildren().clear();
                for (LocalDate d = du; !d.isAfter(au); d = d.plusDays(1)) {
                    LocalDate jour = d;
                    long nombre = lignes.stream().filter(l -> debut(l).toLocalDate().equals(jour)).count();
                    var numero = new Label(d.format(DateTimeFormatter.ofPattern("EEE d", Locale.FRANCE)));
                    numero.getStyleClass().add("jour-nombre");
                    var total = new Label(Long.toString(nombre));
                    total.getStyleClass().add("total-jour");
                    total.setAccessibleText(nombre + " rendez-vous le " + d.format(JOUR));
                    var cellule = new VBox(0, numero, total);
                    cellule.setMinWidth(0);
                    cellule.setPrefWidth(0);
                    cellule.setMaxWidth(Double.MAX_VALUE);
                    cellule.getStyleClass().add("jour-calendrier");
                    if (d.equals(LocalDate.now())) {
                        cellule.getStyleClass().add("jour-actuel");
                    }
                    HBox.setHgrow(cellule, Priority.ALWAYS);
                    jours.getChildren().add(cellule);
                }
            }
        }, du.toString(), au.toString(), valeur(praticien), patient.getText(), valeur(statut));
    }

    static void ouvrirReservation(Espace espace, List<String> rdv, List<String> creneauChoisi, LocalDate jour,
                                   Runnable actualiser) {
        espace.charger(() -> new DonneesReservation(
                espace.client.appeler(Action.CRENEAUX, "", "", ""),
                rdv == null ? espace.client.appeler(Action.PATIENTS, "") : List.of()), donnees -> {
            if (donnees.creneaux().isEmpty()) {
                information(espace, "Aucun créneau disponible. Demandez à l’administrateur d’en créer.");
                return;
            }
            if (rdv == null && donnees.patients().isEmpty()) {
                information(espace, "Créez une fiche patient avant de prendre un rendez-vous.");
                return;
            }
            DatePicker date = calendrier(jour);
            ComboBox<Choix> creneau = choix(List.of(), "");
            creneau.setPromptText("Sélectionner un créneau");
            Label aide = new Label();
            aide.getStyleClass().add("description");
            aide.setWrapText(true);
            var champCreneau = champ("Créneau disponible", creneau);
            champCreneau.getChildren().add(aide);
            Runnable filtrer = () -> {
                var options = donnees.creneaux().stream()
                        .filter(l -> LocalDateTime.parse(l.get(3)).toLocalDate().equals(date.getValue()))
                        .map(l -> new Choix(l.getFirst(), plage(l, 3, 4) + "  ·  " + l.get(2))).toList();
                creneau.getItems().setAll(options);
                creneau.setValue(null);
                aide.setText(options.isEmpty() ? "Aucun créneau ce jour. Choisissez une autre date." : "");
                aide.setManaged(options.isEmpty());
            };
            date.valueProperty().addListener((obs, avant, apres) -> filtrer.run());
            filtrer.run();
            if (creneauChoisi != null) {
                selectionner(creneau, creneauChoisi.getFirst());
            }
            if (rdv == null) {
                ComboBox<Choix> patient = choix(donnees.patients().stream()
                        .map(p -> new Choix(p.getFirst(), p.get(1) + " (n° " + p.getFirst() + ")")).toList(), "");
                patient.setPromptText("Sélectionner un patient");
                TextField motif = texte("");
                Formulaire.afficher(espace, "Nouveau rendez-vous", "Réserver", Action.RESERVER,
                        "Rendez-vous confirmé.", () -> new String[]{requis(valeur(patient), "Choisissez un patient."),
                        requis(valeur(creneau), "Choisissez un créneau."), motif.getText()}, actualiser,
                        champ("Patient", patient), champ("Date", date), champCreneau, champ("Motif administratif", motif));
            } else {
                Formulaire.afficher(espace, "Déplacer le rendez-vous", "Déplacer", Action.DEPLACER,
                        "Rendez-vous déplacé.", () -> new String[]{rdv.getFirst(), requis(valeur(creneau), "Choisissez un créneau.")},
                        actualiser, champ("Nouvelle date", date), champCreneau);
            }
        });
    }

    private record DonneesReservation(List<List<String>> creneaux, List<List<String>> patients) {}

    private static void information(Espace espace, String texte) {
        var alerte = new Alert(Alert.AlertType.INFORMATION, "", new ButtonType("Fermer", ButtonBar.ButtonData.CANCEL_CLOSE));
        alerte.initOwner(espace.application.fenetre);
        alerte.setTitle("MedAgenda");
        alerte.setHeaderText("Rendez-vous");
        texteAlerte(alerte, texte);
        alerte.show();
    }

    static String requis(String valeur, String message) {
        if (valeur.isEmpty()) {
            throw new IllegalArgumentException(message);
        }
        return valeur;
    }

    static String plage(List<String> l, int debut, int fin) {
        return LocalDateTime.parse(l.get(debut)).format(HEURE) + "–" + LocalDateTime.parse(l.get(fin)).format(HEURE);
    }

    private static LocalDateTime debut(List<String> l) { return LocalDateTime.parse(l.get(1)); }

    private static String majuscule(String valeur) { return Character.toUpperCase(valeur.charAt(0)) + valeur.substring(1); }
}
