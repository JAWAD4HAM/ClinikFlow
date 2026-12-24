package fr.medagenda.ui;

import javafx.beans.property.ReadOnlyStringWrapper;
import javafx.collections.FXCollections;
import javafx.fxml.FXMLLoader;
import javafx.scene.Node;
import javafx.beans.binding.Bindings;
import javafx.scene.Parent;
import javafx.scene.control.*;
import javafx.scene.layout.Priority;
import javafx.scene.layout.Region;
import javafx.scene.layout.VBox;
import javafx.scene.shape.SVGPath;
import javafx.util.StringConverter;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;

record Vue(Parent racine, Map<String, Object> elements) {
    static final String THEME = Vue.class.getResource("material.css").toExternalForm();
    static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/uuuu", Locale.FRANCE);

    record Choix(String valeur, String texte) {
        @Override public String toString() { return texte; }
    }

    static Vue ouvrir(String nom) {
        var chargeur = new FXMLLoader(Vue.class.getResource(nom + ".fxml"));
        try {
            return new Vue(chargeur.load(), chargeur.getNamespace());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @SuppressWarnings("unchecked")
    <T extends Node> T noeud(String id) { return (T) elements.get(id); }

    static Button bouton(String texte, String style, Runnable clic) {
        var b = new Button(texte);
        if (!style.isEmpty()) {
            b.getStyleClass().add(style);
        }
        b.setOnAction(e -> clic.run());
        return b;
    }

    static void texteAlerte(Alert alerte, String texte) {
        var contenu = new Label(texte);
        contenu.setWrapText(true);
        contenu.setPrefWidth(350);
        contenu.setMinHeight(Region.USE_PREF_SIZE);
        alerte.getDialogPane().setContent(contenu);
        alerte.getDialogPane().getStylesheets().add(THEME);
    }

    static SVGPath icone(String chemin) {
        var icone = new SVGPath();
        icone.setContent(chemin);
        icone.getStyleClass().add("icone-navigation");
        return icone;
    }

    static TextField texte(String valeur) { return new TextField(valeur); }

    static VBox champ(String libelle, Control controle) {
        var etiquette = new Label(libelle);
        etiquette.getStyleClass().add("etiquette");
        etiquette.setLabelFor(controle);
        controle.setAccessibleText(libelle);
        controle.setMaxWidth(Double.MAX_VALUE);
        return new VBox(3, etiquette, controle);
    }

    static DatePicker calendrier(LocalDate date) {
        var calendrier = new DatePicker();
        configurerDate(calendrier, date);
        return calendrier;
    }

    static void configurerDate(DatePicker controle, LocalDate date) {
        controle.setEditable(false);
        controle.setConverter(new StringConverter<>() {
            @Override public String toString(LocalDate d) { return d == null ? "" : DATE.format(d); }
            @Override public LocalDate fromString(String texte) { return LocalDate.parse(texte, DATE); }
        });
        controle.setValue(date);
        controle.setPrefWidth(126);
    }

    static ComboBox<Choix> choix(List<Choix> valeurs, String selection) {
        var menu = new ComboBox<>(FXCollections.observableArrayList(valeurs));
        menu.setPlaceholder(new Label("Aucun choix disponible"));
        selectionner(menu, selection);
        return menu;
    }

    static void selectionner(ComboBox<Choix> menu, String valeur) {
        menu.setValue(menu.getItems().stream().filter(x -> x.valeur().equals(valeur)).findFirst().orElse(null));
    }

    static String valeur(ComboBox<Choix> menu) {
        return menu.getValue() == null ? "" : menu.getValue().valeur();
    }

    static List<Choix> options(List<List<String>> lignes, String optionVide) {
        var options = new java.util.ArrayList<Choix>();
        if (optionVide != null) {
            options.add(new Choix("", optionVide));
        }
        lignes.forEach(l -> options.add(new Choix(l.getFirst(), l.get(1))));
        return options;
    }

    static void configurerTable(TableView<List<String>> table, String nom, String vide) {
        table.setAccessibleText(nom);
        table.setColumnResizePolicy(TableView.CONSTRAINED_RESIZE_POLICY_ALL_COLUMNS);
        var message = new Label();
        message.setWrapText(true);
        message.textProperty().bind(Bindings.when(table.disabledProperty()).then("Chargement en cours…").otherwise(vide));
        table.setPlaceholder(message);
        table.getSelectionModel().setSelectionMode(SelectionMode.SINGLE);
        VBox.setVgrow(table, Priority.ALWAYS);
    }

    static TableColumn<List<String>, String> colonne(TableView<List<String>> table, String titre, double largeur,
                        Function<List<String>, String> valeur) {
        TableColumn<List<String>, String> colonne = new TableColumn<>(titre);
        colonne.setPrefWidth(largeur);
        colonne.setMinWidth(Math.min(largeur, 95));
        if (largeur <= 60) {
            colonne.setMaxWidth(largeur + 8);
        }
        colonne.setCellValueFactory(c -> new ReadOnlyStringWrapper(valeur.apply(c.getValue())));
        colonne.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean vide) {
                super.updateItem(item, vide);
                setText(vide ? null : item);
                setTooltip(vide || item == null ? null : new Tooltip(item));
            }
        });
        colonne.setReorderable(false);
        table.getColumns().add(colonne);
        return colonne;
    }

    static <E extends Enum<E>> void etat(TableView<List<String>> table, String titre, int index, Class<E> type) {
        var colonne = colonne(table, titre, 115, l -> l.get(index));
        colonne.setMinWidth(104);
        colonne.setMaxWidth(130);
        colonne.setCellFactory(c -> new TableCell<>() {
            @Override protected void updateItem(String item, boolean vide) {
                super.updateItem(item, vide);
                setGraphic(null);
                setText(null);
                if (!vide && item != null) {
                    Label badge = new Label(Enum.valueOf(type, item).toString());
                    badge.getStyleClass().addAll("statut", "statut-" + item.toLowerCase(Locale.ROOT));
                    setAccessibleText(badge.getText());
                    setGraphic(badge);
                } else {
                    setAccessibleText(null);
                }
            }
        });
    }

    static void remplir(TableView<List<String>> table, Label compteur, List<List<String>> lignes) {
        var selection = table.getSelectionModel().getSelectedItem();
        table.getItems().setAll(lignes);
        if (selection != null) {
            lignes.stream().filter(l -> l.getFirst().equals(selection.getFirst())).findFirst()
                    .ifPresent(l -> table.getSelectionModel().select(l));
        }
        compteur.setText(lignes.size() + (lignes.size() == 1 ? " résultat" : " résultats"));
    }
}
