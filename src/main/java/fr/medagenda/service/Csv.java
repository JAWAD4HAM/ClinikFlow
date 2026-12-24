package fr.medagenda.service;

import fr.medagenda.dao.CabinetDao;
import fr.medagenda.model.*;

import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static fr.medagenda.model.EtatCreneau.DISPONIBLE;
import static fr.medagenda.model.EtatCreneau.RESERVE;
import static fr.medagenda.model.StatutRendezVous.ANNULE;
import static fr.medagenda.service.Validation.*;

public enum Csv {
    PATIENTS("Patients", "patients_demo.csv", "id,nom,telephone,email"),
    PRATICIENS("Praticiens", "praticiens.csv", "id,nom,specialite"),
    AGENDA("Agenda", "rendezvous.csv", "id,patientId,creneauId,praticienId,debut,fin,motifAdministratif,statut");

    private record ReferencesAgenda(Map<Integer, Patient> patients, Map<Integer, Praticien> praticiens,
                                    Map<Integer, Creneau> creneaux, List<Horaire> horaires) {}

    public static final int LIMITE = 4 * 1024 * 1024;
    private final String libelle;
    private final String fichier;
    private final String entete;
    private final List<String> colonnes;

    Csv(String libelle, String fichier, String entete) {
        this.libelle = libelle;
        this.fichier = fichier;
        this.entete = entete;
        colonnes = List.of(entete.split(","));
    }

    public String fichier() { return fichier; }
    @Override public String toString() { return libelle; }

    int importer(Connection c, String contenu) throws SQLException {
        exiger(contenu.getBytes(StandardCharsets.UTF_8).length <= LIMITE, "La taille du fichier dépasse 4 Mio.");
        List<String> lignes = contenu.replaceFirst("^\uFEFF", "").lines().toList();
        exiger(!lignes.isEmpty() && lireLigne(lignes.getFirst(), 1).equals(colonnes),
                "Ligne 1 : en-tête attendu « " + entete + " ».");
        Set<Integer> ids = new HashSet<>(switch (this) {
            case PATIENTS -> CabinetDao.patients(c).keySet();
            case PRATICIENS -> CabinetDao.praticiens(c).keySet();
            case AGENDA -> CabinetDao.agenda(c).stream().map(RendezVous::id).toList();
        });
        var references = this == AGENDA ? new ReferencesAgenda(CabinetDao.patients(c),
                CabinetDao.praticiens(c), CabinetDao.creneaux(c), CabinetDao.horaires(c)) : null;
        for (int i = 1; i < lignes.size(); i++) {
            try {
                List<String> champs = lireLigne(lignes.get(i), i + 1);
                int id = id(champs.getFirst());
                exiger(ids.add(id), "L’identifiant " + id + " existe déjà.");
                switch (this) {
                    case PATIENTS -> CabinetDao.inserer(c, patient(id, champs.get(1), champs.get(2), champs.get(3)));
                    case PRATICIENS -> CabinetDao.inserer(c, praticien(id, champs.get(1), champs.get(2)));
                    case AGENDA -> importerRendezVous(c, champs, id, references);
                }
            } catch (IllegalArgumentException e) {
                throw new IllegalArgumentException("Ligne " + (i + 1) + " : " + e.getMessage(), e);
            }
        }
        return lignes.size() - 1;
    }

    private List<String> lireLigne(String ligne, int numero) {
        List<String> valeurs = new ArrayList<>();
        int position = 0;
        while (true) {
            String champ;
            if (position < ligne.length() && ligne.charAt(position) == '"') {
                StringBuilder texte = new StringBuilder();
                int fin = ligne.indexOf('"', ++position);
                while (fin >= 0 && fin + 1 < ligne.length() && ligne.charAt(fin + 1) == '"') {
                    texte.append(ligne, position, fin + 1);
                    position = fin + 2;
                    fin = ligne.indexOf('"', position);
                }
                exiger(fin >= 0, "Guillemets non fermés à la ligne " + numero + ".");
                champ = texte.append(ligne, position, fin).toString();
                position = fin + 1;
            } else {
                int virgule = ligne.indexOf(',', position);
                int fin = virgule == -1 ? ligne.length() : virgule;
                champ = ligne.substring(position, fin);
                exiger(!champ.contains("\""), "Guillemets inattendus à la ligne " + numero + ".");
                position = fin;
            }
            valeurs.add(champ);
            if (position == ligne.length()) {
                exiger(valeurs.size() == colonnes.size(), "Nombre de colonnes incorrect à la ligne " + numero + ".");
                return valeurs;
            }
            exiger(ligne.charAt(position) == ',', "Virgule attendue à la ligne " + numero + ".");
            exiger(valeurs.size() < colonnes.size(), "Trop de colonnes à la ligne " + numero + ".");
            position++;
        }
    }

    private static void importerRendezVous(Connection c, List<String> champs, int id, ReferencesAgenda references)
            throws SQLException {
        int patient = id(champs.get(1));
        int creneauId = id(champs.get(2));
        int praticien = id(champs.get(3));
        var debut = dateHeure(champs.get(4));
        var fin = dateHeure(champs.get(5));
        String motif = texte(champs.get(6), "Motif administratif", 160);
        var statut = choix(StatutRendezVous.class, champs.get(7), "Statut");
        trouver(references.patients(), patient, "Patient");
        trouver(references.praticiens(), praticien, "Praticien");
        var creneaux = references.creneaux();
        Creneau creneau = creneaux.get(creneauId);
        if (creneau == null) {
            creneau = new Creneau(creneauId, praticien, debut, fin, DISPONIBLE);
            AgendaService.verifierCreneau(creneau, references.horaires(), creneaux);
            CabinetDao.inserer(c, creneau);
        } else {
            exiger(creneau.praticienId() == praticien && creneau.debut().equals(debut) && creneau.fin().equals(fin),
                    "Les références et heures ne correspondent pas au créneau n° " + creneauId + ".");
        }
        if (statut != ANNULE) {
            AgendaService.verifierDisponibilitePatient(c, patient, creneau, null);
            AgendaService.occuper(c, creneau, references.horaires());
            creneau = new Creneau(creneauId, praticien, debut, fin, RESERVE);
        }
        creneaux.put(creneauId, creneau);
        CabinetDao.inserer(c, new RendezVous(id, patient, creneauId, motif, statut));
    }

    String exporter(Connection c) throws SQLException {
        Stream<List<String>> lignes = switch (this) {
            case PATIENTS -> CabinetDao.patients(c).values().stream()
                    .map(p -> List.of(p.id().toString(), p.nom(), p.telephone(), p.email()));
            case PRATICIENS -> CabinetDao.praticiens(c).values().stream()
                    .map(p -> List.of(p.id().toString(), p.nom(), p.specialite()));
            case AGENDA -> AgendaService.filtrer(c, null, null, null, "", "TOUS").stream().map(AgendaService.Ligne::csv);
        };
        String contenu = entete + "\r\n" + lignes.map(ligne -> ligne.stream().map(Csv::echapper)
                .collect(Collectors.joining(",")) + "\r\n").collect(Collectors.joining());
        exiger(contenu.getBytes(StandardCharsets.UTF_8).length <= LIMITE, "L’export dépasse la taille maximale de 4 Mio.");
        return contenu;
    }

    private static String echapper(String valeur) {
        return valeur.contains(",") || valeur.contains("\"") ? "\"" + valeur.replace("\"", "\"\"") + "\"" : valeur;
    }
}
