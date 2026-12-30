package fr.medagenda.service;

import fr.medagenda.dao.CabinetDao;
import fr.medagenda.model.*;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;

import static fr.medagenda.model.EtatCreneau.*;
import static fr.medagenda.model.StatutRendezVous.*;
import static fr.medagenda.service.Validation.*;

final class AgendaService {
    record Ligne(RendezVous rendezVous, Creneau creneau, Patient patient, Praticien praticien) {
        List<String> cellules(Role role) {
            boolean coordonnees = role == Role.SECRETAIRE;
            return List.of(rendezVous.id().toString(), creneau.debut().toString(), creneau.fin().toString(),
                    patient.nom(), praticien.nom(), rendezVous.motifAdministratif(), rendezVous.statut().name(),
                    coordonnees ? patient.telephone() : "", coordonnees ? patient.email() : "");
        }

        List<String> csv() {
            return List.of(rendezVous.id().toString(), patient.id().toString(), creneau.id().toString(),
                    praticien.id().toString(), creneau.debut().toString(), creneau.fin().toString(),
                    rendezVous.motifAdministratif(), rendezVous.statut().name());
        }
    }

    private AgendaService() {}

    static List<Ligne> filtrer(Connection c, LocalDate du, LocalDate au, Integer praticien, String patient,
                              String statut) throws SQLException {
        exiger(du == null || au == null || !au.isBefore(du), "La date de fin doit suivre la date de début.");
        if (!statut.isEmpty() && !statut.equals("ACTIFS") && !statut.equals("TOUS")) {
            choix(StatutRendezVous.class, statut, "Statut");
        }
        Map<Integer, Creneau> creneaux = CabinetDao.creneaux(c);
        Map<Integer, Patient> patients = CabinetDao.patients(c);
        Map<Integer, Praticien> praticiens = CabinetDao.praticiens(c);
        List<RendezVous> agenda = CabinetDao.agenda(c);
        return agenda.stream()
                .filter(r -> statut.isEmpty() || statut.equals("TOUS") || statut.equals(r.statut().name())
                        || (statut.equals("ACTIFS") && r.statut() != ANNULE))
                .map(r -> new Ligne(r, creneaux.get(r.creneauId()), patients.get(r.patientId()),
                        praticiens.get(creneaux.get(r.creneauId()).praticienId())))
                .filter(l -> du == null || !l.creneau().debut().toLocalDate().isBefore(du))
                .filter(l -> au == null || !l.creneau().debut().toLocalDate().isAfter(au))
                .filter(l -> praticien == null || praticien.equals(l.praticien().id()))
                .filter(l -> correspond(l.patient().nom(), patient) || l.patient().id().toString().equals(patient.strip()))
                .sorted(Comparator.comparing((Ligne l) -> l.creneau().debut())
                        .thenComparing(l -> l.rendezVous().id()))
                .toList();
    }

    static boolean correspond(String nom, String recherche) {
        return nom.toLowerCase(Locale.ROOT).contains(recherche.strip().toLowerCase(Locale.ROOT));
    }

    static List<List<String>> statistiques(Connection c, LocalDate du, LocalDate au) throws SQLException {
        List<Ligne> agenda = filtrer(c, du, au, null, "", "TOUS");
        var parStatut = agenda.stream().collect(Collectors.groupingBy(l -> l.rendezVous().statut(), Collectors.counting()));
        var parPraticien = agenda.stream().collect(Collectors.groupingBy(Ligne::praticien, Collectors.counting()));
        long annules = parStatut.getOrDefault(ANNULE, 0L);
        double taux = agenda.isEmpty() ? 0 : 100.0 * annules / agenda.size();
        List<List<String>> lignes = new java.util.ArrayList<>();
        lignes.add(List.of(Integer.toString(agenda.size()), parStatut.getOrDefault(CONFIRME, 0L).toString(),
                Long.toString(annules), parStatut.getOrDefault(CLOTURE, 0L).toString(), Double.toString(taux)));
        CabinetDao.praticiens(c).values().forEach(p ->
                lignes.add(List.of(p.nom(), parPraticien.getOrDefault(p, 0L).toString(), p.id().toString())));
        return lignes;
    }

    static void reserver(Connection c, int patient, int creneau, String motif) throws SQLException {
        trouver(CabinetDao.patients(c), patient, "Patient");
        Creneau cible = trouver(CabinetDao.creneaux(c), creneau, "Créneau");
        verifierDisponibilitePatient(c, patient, cible, null);
        occuper(c, cible, CabinetDao.horaires(c));
        CabinetDao.inserer(c, new RendezVous(null, patient, creneau, texte(motif, "Motif administratif", 160), CONFIRME));
    }

    static void deplacer(Connection c, int id, int cible) throws SQLException {
        RendezVous rendezVous = confirme(c, id, null);
        exiger(rendezVous.creneauId() != cible, "Choisissez un autre créneau.");
        Creneau prochain = trouver(CabinetDao.creneaux(c), cible, "Créneau");
        verifierDisponibilitePatient(c, rendezVous.patientId(), prochain, id);
        occuper(c, prochain, CabinetDao.horaires(c));
        CabinetDao.mettreAJour(c, new RendezVous(id, rendezVous.patientId(), cible, rendezVous.motifAdministratif(), CONFIRME));
        liberer(c, rendezVous.creneauId());
    }

    static void verifierDisponibilitePatient(Connection c, int patient, Creneau cible, Integer rendezVous)
            throws SQLException {
        exiger(!CabinetDao.patientOccupe(c, patient, cible, rendezVous),
                "Ce patient a déjà un rendez-vous sur cette plage.");
    }

    static void terminer(Connection c, int id, Integer praticien, StatutRendezVous statut) throws SQLException {
        appliquerStatut(c, confirme(c, id, praticien), statut);
    }

    static void changerStatut(Connection c, int id, int praticien, StatutRendezVous statut) throws SQLException {
        RendezVous rendezVous = accessible(c, id, praticien);
        if (rendezVous.statut() == statut) return;
        if (rendezVous.statut() == ANNULE) {
            Creneau cible = trouver(CabinetDao.creneaux(c), rendezVous.creneauId(), "Créneau");
            verifierDisponibilitePatient(c, rendezVous.patientId(), cible, id);
            occuper(c, cible, CabinetDao.horaires(c));
        }
        appliquerStatut(c, rendezVous, statut);
    }

    private static void appliquerStatut(Connection c, RendezVous rendezVous, StatutRendezVous statut) throws SQLException {
        int id = rendezVous.id();
        CabinetDao.mettreAJour(c, new RendezVous(id, rendezVous.patientId(), rendezVous.creneauId(),
                rendezVous.motifAdministratif(), statut));
        if (statut == ANNULE) {
            liberer(c, rendezVous.creneauId());
        }
    }

    static void occuper(Connection c, Creneau creneau, List<Horaire> horaires) throws SQLException {
        exiger(creneau.etat() == DISPONIBLE, "Ce créneau n’est plus disponible. Actualisez la liste.");
        exiger(couvert(creneau, horaires), "Ce créneau est en dehors des horaires de travail.");
        exiger(CabinetDao.changerEtat(c, creneau.id(), DISPONIBLE, RESERVE),
                "Ce créneau n’est plus disponible. Actualisez la liste.");
    }

    static void verifierCreneau(Creneau s, List<Horaire> horaires, Map<Integer, Creneau> creneaux) {
        exiger(s.fin().isAfter(s.debut()) && s.debut().toLocalDate().equals(s.fin().toLocalDate()),
                "Le créneau doit finir après son début, le même jour.");
        exiger(couvert(s, horaires), "Le créneau est en dehors des horaires de travail du praticien.");
        exiger(creneaux.values().stream().noneMatch(a -> a.praticienId().equals(s.praticienId())
                        && a.debut().isBefore(s.fin()) && s.debut().isBefore(a.fin())),
                "Le créneau chevauche un créneau existant pour ce praticien.");
    }

    static boolean couvert(Creneau s, List<Horaire> horaires) {
        return horaires.stream().anyMatch(h -> h.praticienId().equals(s.praticienId())
                && h.jour() == s.debut().getDayOfWeek() && !s.debut().toLocalTime().isBefore(h.debut())
                && !s.fin().toLocalTime().isAfter(h.fin()));
    }

    private static RendezVous confirme(Connection c, int id, Integer praticien) throws SQLException {
        var rendezVous = accessible(c, id, praticien);
        exiger(rendezVous.statut() == CONFIRME, "Seul un rendez-vous confirmé peut être modifié.");
        return rendezVous;
    }

    private static RendezVous accessible(Connection c, int id, Integer praticien) throws SQLException {
        var rendezVous = CabinetDao.agenda(c).stream().filter(r -> r.id() == id).findFirst().orElse(null);
        exiger(rendezVous != null && (praticien == null
                        || Objects.equals(CabinetDao.creneaux(c).get(rendezVous.creneauId()).praticienId(), praticien)),
                "Rendez-vous inaccessible.");
        return rendezVous;
    }

    private static void liberer(Connection c, int id) throws SQLException {
        exiger(CabinetDao.changerEtat(c, id, RESERVE, DISPONIBLE), "Impossible de libérer le créneau.");
    }
}
