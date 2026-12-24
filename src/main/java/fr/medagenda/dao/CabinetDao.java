package fr.medagenda.dao;

import fr.medagenda.model.*;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

import static fr.medagenda.dao.Base.*;

public final class CabinetDao {
    private CabinetDao() {}

    public record Compte(Utilisateur utilisateur, String secret) {}

    public static Map<Integer, Patient> patients(Connection c) throws SQLException {
        return parId(requete(c, "SELECT id, nom, telephone, email FROM Patient ORDER BY id",
                r -> new Patient(r.getInt(1), r.getString(2), r.getString(3), r.getString(4))), Patient::id);
    }

    public static Map<Integer, Praticien> praticiens(Connection c) throws SQLException {
        return parId(requete(c, "SELECT id, nom, specialite FROM Praticien ORDER BY id",
                r -> new Praticien(r.getInt(1), r.getString(2), r.getString(3))), Praticien::id);
    }

    public static Map<Integer, Creneau> creneaux(Connection c) throws SQLException {
        return parId(requete(c, "SELECT id, praticien_id, debut, fin, etat FROM Creneau ORDER BY debut, id",
                r -> new Creneau(r.getInt(1), r.getInt(2), r.getObject(3, LocalDateTime.class),
                        r.getObject(4, LocalDateTime.class), EtatCreneau.valueOf(r.getString(5)))), Creneau::id);
    }

    public static boolean patientOccupe(Connection c, int patient, Creneau cible, Integer rendezVous)
            throws SQLException {
        return !requete(c, """
                SELECT r.id FROM RendezVous r JOIN Creneau s ON s.id = r.creneau_id
                WHERE r.patient_id = ? AND r.statut <> 'ANNULE' AND r.id <> ?
                    AND s.debut < ? AND s.fin > ?
                LIMIT 1
                """, r -> r.getInt(1), patient, rendezVous == null ? 0 : rendezVous, cible.fin(), cible.debut()).isEmpty();
    }

    public static List<RendezVous> agenda(Connection c) throws SQLException {
        return requete(c, "SELECT id, patient_id, creneau_id, motif, statut FROM RendezVous ORDER BY id",
                r -> new RendezVous(r.getInt(1), r.getInt(2), r.getInt(3), r.getString(4),
                        StatutRendezVous.valueOf(r.getString(5))));
    }

    public static List<Horaire> horaires(Connection c) throws SQLException {
        return requete(c, "SELECT id, praticien_id, jour, debut, fin FROM Horaire ORDER BY praticien_id, jour, debut",
                r -> new Horaire(r.getInt(1), r.getInt(2), DayOfWeek.of(r.getInt(3)),
                        r.getObject(4, LocalTime.class), r.getObject(5, LocalTime.class)));
    }

    public static List<Compte> comptes(Connection c) throws SQLException {
        return requete(c, "SELECT id, identifiant, role, praticien_id, actif, secret FROM Utilisateur ORDER BY identifiant",
                r -> new Compte(new Utilisateur(r.getInt(1), r.getString(2), Role.valueOf(r.getString(3)),
                        r.getObject(4, Integer.class), r.getBoolean(5)), r.getString(6)));
    }

    public static void inserer(Connection c, Patient p) throws SQLException {
        modifier(c, "INSERT INTO Patient VALUES (?, ?, ?, ?)",
                p.id() == null ? prochainId(c, "Patient") : p.id(), p.nom(), p.telephone(), p.email());
    }

    public static void mettreAJour(Connection c, Patient p) throws SQLException {
        modifier(c, "UPDATE Patient SET nom=?, telephone=?, email=? WHERE id=?",
                p.nom(), p.telephone(), p.email(), p.id());
    }

    public static void inserer(Connection c, Praticien p) throws SQLException {
        modifier(c, "INSERT INTO Praticien VALUES (?, ?, ?)",
                p.id() == null ? prochainId(c, "Praticien") : p.id(), p.nom(), p.specialite());
    }

    public static void mettreAJour(Connection c, Praticien p) throws SQLException {
        modifier(c, "UPDATE Praticien SET nom=?, specialite=? WHERE id=?", p.nom(), p.specialite(), p.id());
    }

    public static void enregistrer(Connection c, Horaire h) throws SQLException {
        if (h.id() == null) {
            modifier(c, "INSERT INTO Horaire VALUES (?, ?, ?, ?, ?)", prochainId(c, "Horaire"),
                    h.praticienId(), h.jour().getValue(), h.debut(), h.fin());
        } else {
            modifier(c, "UPDATE Horaire SET praticien_id=?, jour=?, debut=?, fin=? WHERE id=?",
                    h.praticienId(), h.jour().getValue(), h.debut(), h.fin(), h.id());
        }
    }

    public static void supprimerHoraire(Connection c, int id) throws SQLException {
        modifier(c, "DELETE FROM Horaire WHERE id=?", id);
    }

    public static void inserer(Connection c, Creneau s) throws SQLException {
        modifier(c, "INSERT INTO Creneau VALUES (?, ?, ?, ?, ?)",
                s.id() == null ? prochainId(c, "Creneau") : s.id(), s.praticienId(), s.debut(), s.fin(), s.etat().name());
    }

    public static boolean changerEtat(Connection c, int id, EtatCreneau avant, EtatCreneau apres) throws SQLException {
        return modifier(c, "UPDATE Creneau SET etat=? WHERE id=? AND etat=?", apres.name(), id, avant.name()) == 1;
    }

    public static void inserer(Connection c, RendezVous r) throws SQLException {
        modifier(c, "INSERT INTO RendezVous (id, patient_id, creneau_id, motif, statut) VALUES (?, ?, ?, ?, ?)",
                r.id() == null ? prochainId(c, "RendezVous") : r.id(), r.patientId(), r.creneauId(),
                r.motifAdministratif(), r.statut().name());
    }

    public static void mettreAJour(Connection c, RendezVous r) throws SQLException {
        modifier(c, "UPDATE RendezVous SET creneau_id=?, statut=? WHERE id=?",
                r.creneauId(), r.statut().name(), r.id());
    }

    public static void enregistrer(Connection c, Compte compte) throws SQLException {
        Utilisateur u = compte.utilisateur();
        if (u.id() == null) {
            modifier(c, "INSERT INTO Utilisateur VALUES (?, ?, ?, ?, ?, ?)", prochainId(c, "Utilisateur"),
                    u.identifiant(), compte.secret(), u.role().name(), u.praticienId(), u.actif());
        } else {
            modifier(c, "UPDATE Utilisateur SET identifiant=?, secret=?, role=?, praticien_id=?, actif=? WHERE id=?",
                    u.identifiant(), compte.secret(), u.role().name(), u.praticienId(), u.actif(), u.id());
        }
    }

    private static <T> Map<Integer, T> parId(List<T> valeurs, Function<T, Integer> id) {
        return valeurs.stream().collect(Collectors.toMap(id, Function.identity(), (a, b) -> a, LinkedHashMap::new));
    }
}
