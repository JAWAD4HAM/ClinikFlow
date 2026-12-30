package fr.medagenda.service;

import fr.medagenda.dao.Base;
import fr.medagenda.dao.CabinetDao;
import fr.medagenda.dao.CabinetDao.Compte;
import fr.medagenda.model.*;
import fr.medagenda.network.Action;

import java.sql.Connection;
import java.sql.SQLException;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static fr.medagenda.model.EtatCreneau.*;
import static fr.medagenda.model.Role.*;
import static fr.medagenda.model.StatutRendezVous.*;
import static fr.medagenda.service.Validation.*;

public final class CabinetService {
    private final Base base;

    public CabinetService(Base base) {
        this.base = base;
    }

    public Compte connecter(String identifiant, String motDePasse) throws SQLException {
        String login = identifiant.strip().toLowerCase(Locale.ROOT);
        Compte compte = base.lire(c -> CabinetDao.comptes(c).stream()
                .filter(a -> a.utilisateur().identifiant().equals(login) && a.utilisateur().actif())
                .findFirst().orElse(null));
        exiger(compte != null && MotsDePasse.verifier(motDePasse, compte.secret()),
                "Identifiant ou mot de passe incorrect.");
        return compte;
    }

    public String nomPraticien(Utilisateur utilisateur) throws SQLException {
        if (utilisateur.praticienId() == null) return "";
        return base.lire(c -> trouver(CabinetDao.praticiens(c), utilisateur.praticienId(), "Praticien").nom());
    }

    public List<List<String>> executer(Compte session, Action action, List<String> args) throws SQLException {
        exiger(args.size() == action.arguments(), "Nombre de paramètres incorrect.");
        exiger(session != null && action.autorise(session.utilisateur().role()), "Accès refusé pour ce rôle.");
        Base.Operation<List<List<String>>> operation = c -> {
            exiger(CabinetDao.comptes(c).contains(session), "Session expirée. Reconnectez-vous.");
            return traiter(c, session.utilisateur(), action, args);
        };
        return action.ecriture() ? base.transaction(operation) : base.lire(operation);
    }

    private List<List<String>> traiter(Connection c, Utilisateur u, Action action, List<String> a) throws SQLException {
        return switch (action) {
            case CONNEXION -> throw new IllegalArgumentException("Ouvrez une nouvelle connexion.");
            case PATIENTS -> CabinetDao.patients(c).values().stream()
                    .filter(p -> AgendaService.correspond(p.nom(), a.getFirst()) || p.id().toString().equals(a.getFirst().strip()))
                    .map(p -> List.of(p.id().toString(), p.nom(), p.telephone(), p.email())).toList();
            case PATIENT_ENREGISTRER -> {
                Integer id = idFacultatif(a.getFirst());
                Patient p = patient(id, a.get(1), a.get(2), a.get(3));
                if (id == null) {
                    CabinetDao.inserer(c, p);
                } else {
                    trouver(CabinetDao.patients(c), id, "Patient");
                    CabinetDao.mettreAJour(c, p);
                }
                yield List.of();
            }
            case PRATICIENS -> CabinetDao.praticiens(c).values().stream()
                    .map(p -> List.of(p.id().toString(), p.nom(), p.specialite())).toList();
            case PRATICIEN_ENREGISTRER -> {
                Integer id = idFacultatif(a.getFirst());
                Praticien p = praticien(id, a.get(1), a.get(2));
                if (id == null) {
                    CabinetDao.inserer(c, p);
                } else {
                    trouver(CabinetDao.praticiens(c), id, "Praticien");
                    CabinetDao.mettreAJour(c, p);
                }
                yield List.of();
            }
            case COMPTES -> CabinetDao.comptes(c).stream().map(Compte::utilisateur)
                    .map(x -> List.of(x.id().toString(), x.identifiant(), x.role().name(),
                            Objects.toString(x.praticienId(), ""), Boolean.toString(x.actif()))).toList();
            case COMPTE_ENREGISTRER -> {
                enregistrerCompte(c, a);
                yield List.of();
            }
            case HORAIRES -> horaires(c);
            case HORAIRE_ENREGISTRER -> {
                enregistrerHoraire(c, a);
                yield List.of();
            }
            case HORAIRE_SUPPRIMER -> {
                int id = id(a.getFirst());
                Horaire h = CabinetDao.horaires(c).stream().filter(x -> x.id() == id).findFirst().orElseThrow(
                        () -> new IllegalArgumentException("Horaire introuvable."));
                CabinetDao.supprimerHoraire(c, id);
                verifierHoraires(c, h.praticienId());
                yield List.of();
            }
            case CRENEAUX -> creneaux(c, u.role(), a);
            case CRENEAU_CREER -> {
                int praticien = id(a.getFirst());
                var jour = date(a.get(1));
                var s = new Creneau(null, praticien, jour.atTime(heure(a.get(2))), jour.atTime(heure(a.get(3))),
                        etatAdministratif(a.get(4)));
                trouver(CabinetDao.praticiens(c), praticien, "Praticien");
                AgendaService.verifierCreneau(s, CabinetDao.horaires(c), CabinetDao.creneaux(c));
                CabinetDao.inserer(c, s);
                yield List.of();
            }
            case CRENEAU_ETAT -> {
                int id = id(a.getFirst());
                var s = trouver(CabinetDao.creneaux(c), id, "Créneau");
                var etat = etatAdministratif(a.get(1));
                exiger(s.etat() != RESERVE, "Ce créneau est lié à un rendez-vous.");
                exiger(etat != DISPONIBLE || AgendaService.couvert(s, CabinetDao.horaires(c)),
                        "Le créneau est en dehors des horaires de travail.");
                exiger(CabinetDao.changerEtat(c, id, s.etat(), etat), "Le créneau a changé. Actualisez la liste.");
                yield List.of();
            }
            case AGENDA -> AgendaService.filtrer(c, dateFacultative(a.get(0)), dateFacultative(a.get(1)),
                            u.role() == PRATICIEN ? u.praticienId() : idFacultatif(a.get(2)), a.get(3),
                            a.get(4).isEmpty() ? "ACTIFS" : a.get(4))
                    .stream().map(ligne -> ligne.cellules(u.role())).toList();
            case RESERVER -> {
                AgendaService.reserver(c, id(a.get(0)), id(a.get(1)), a.get(2));
                yield List.of();
            }
            case DEPLACER -> {
                AgendaService.deplacer(c, id(a.get(0)), id(a.get(1)));
                yield List.of();
            }
            case STATUT_RENDEZ_VOUS -> {
                AgendaService.changerStatut(c, id(a.getFirst()), u.praticienId(),
                        choix(StatutRendezVous.class, a.get(1), "Statut"));
                yield List.of();
            }
            case ANNULER, CLOTURER -> {
                AgendaService.terminer(c, id(a.getFirst()), u.praticienId(), action == Action.ANNULER ? ANNULE : CLOTURE);
                yield List.of();
            }
            case STATISTIQUES -> AgendaService.statistiques(c, date(a.get(0)), date(a.get(1)));
            case CSV_IMPORTER -> {
                Csv csv = csv(u.role(), a.getFirst());
                yield List.of(List.of(Integer.toString(csv.importer(c, a.get(1)))));
            }
            case CSV_EXPORTER -> List.of(List.of(csv(u.role(), a.getFirst()).exporter(c)));
        };
    }

    private static Csv csv(Role role, String type) {
        Csv csv = choix(Csv.class, type, "Type de fichier");
        exiger(role == ADMINISTRATEUR ? csv == Csv.PRATICIENS : csv != Csv.PRATICIENS,
                "Accès refusé à cette liste pour ce rôle.");
        return csv;
    }

    private static List<List<String>> horaires(Connection c) throws SQLException {
        var praticiens = CabinetDao.praticiens(c);
        return CabinetDao.horaires(c).stream().map(h -> List.of(h.id().toString(), h.praticienId().toString(),
                praticiens.get(h.praticienId()).nom(), h.jour().name(), h.debut().toString(), h.fin().toString())).toList();
    }

    private static List<List<String>> creneaux(Connection c, Role role, List<String> a) throws SQLException {
        LocalDate du = dateFacultative(a.get(0));
        LocalDate au = dateFacultative(a.get(1));
        Integer praticien = idFacultatif(a.get(2));
        exiger(du == null || au == null || !au.isBefore(du), "La date de fin doit suivre la date de début.");
        var praticiens = CabinetDao.praticiens(c);
        return CabinetDao.creneaux(c).values().stream()
                .filter(s -> role == ADMINISTRATEUR || s.etat() == DISPONIBLE)
                .filter(s -> praticien == null || s.praticienId().equals(praticien))
                .filter(s -> du == null || !s.debut().toLocalDate().isBefore(du))
                .filter(s -> au == null || !s.debut().toLocalDate().isAfter(au))
                .map(s -> List.of(s.id().toString(), s.praticienId().toString(), praticiens.get(s.praticienId()).nom(),
                        s.debut().toString(), s.fin().toString(), s.etat().name())).toList();
    }

    private static void enregistrerHoraire(Connection c, List<String> a) throws SQLException {
        Integer id = idFacultatif(a.getFirst());
        int praticien = id(a.get(1));
        var jour = choix(DayOfWeek.class, a.get(2), "Jour");
        var debut = heure(a.get(3));
        var fin = heure(a.get(4));
        var horaires = CabinetDao.horaires(c);
        var ancien = horaires.stream().filter(h -> h.id().equals(id)).findFirst().orElse(null);
        exiger(id == null || ancien != null, "Horaire introuvable.");
        trouver(CabinetDao.praticiens(c), praticien, "Praticien");
        exiger(fin.isAfter(debut), "L’heure de fin doit suivre l’heure de début.");
        exiger(horaires.stream().noneMatch(h -> !h.id().equals(id) && h.praticienId() == praticien && h.jour() == jour
                        && h.debut().isBefore(fin) && debut.isBefore(h.fin())),
                "Cette plage chevauche un horaire du praticien.");
        CabinetDao.enregistrer(c, new Horaire(id, praticien, jour, debut, fin));
        verifierHoraires(c, praticien);
        if (ancien != null && ancien.praticienId() != praticien) {
            verifierHoraires(c, ancien.praticienId());
        }
    }

    private static void verifierHoraires(Connection c, int praticien) throws SQLException {
        var horaires = CabinetDao.horaires(c);
        var aujourdHui = LocalDate.now().atStartOfDay();
        exiger(CabinetDao.creneaux(c).values().stream().noneMatch(s -> s.praticienId() == praticien
                        && s.etat() != INDISPONIBLE && !s.debut().isBefore(aujourdHui) && !AgendaService.couvert(s, horaires)),
                "Des créneaux disponibles ou réservés sortiraient des horaires. Gérez ces créneaux avant de continuer.");
    }

    private static void enregistrerCompte(Connection c, List<String> a) throws SQLException {
        Integer id = idFacultatif(a.getFirst());
        var comptes = CabinetDao.comptes(c);
        var ancien = comptes.stream().filter(x -> x.utilisateur().id().equals(id)).findFirst().orElse(null);
        exiger(id == null || ancien != null, "Compte introuvable.");
        String login = texte(a.get(1), "Identifiant", 40).toLowerCase(Locale.ROOT);
        exiger(login.matches("[a-z0-9._-]+"), "Utilisez des lettres sans accent, des chiffres, ou . _ - pour l’identifiant.");
        Role role = choix(Role.class, a.get(3), "Rôle");
        Integer praticien = idFacultatif(a.get(4));
        boolean actif = booleen(a.get(5));
        exiger((role == PRATICIEN) == (praticien != null), "Associez un praticien uniquement aux comptes praticiens.");
        if (praticien != null) {
            trouver(CabinetDao.praticiens(c), praticien, "Praticien");
        }
        var autres = comptes.stream().map(Compte::utilisateur).filter(x -> !x.id().equals(id)).toList();
        exiger(autres.stream().noneMatch(x -> x.identifiant().equals(login)), "Cet identifiant est déjà utilisé.");
        exiger(praticien == null || autres.stream().noneMatch(x -> praticien.equals(x.praticienId())),
                "Ce praticien possède déjà un compte.");
        exiger(actif && role == ADMINISTRATEUR || autres.stream().anyMatch(x -> x.actif() && x.role() == ADMINISTRATEUR),
                "Il doit rester au moins un administrateur actif.");
        String secret = a.get(2).isEmpty() && ancien != null ? ancien.secret() : MotsDePasse.encoder(a.get(2));
        CabinetDao.enregistrer(c, new Compte(new Utilisateur(id, login, role, praticien, actif), secret));
    }

    private static EtatCreneau etatAdministratif(String valeur) {
        var etat = choix(EtatCreneau.class, valeur, "État");
        exiger(etat != RESERVE, "Seul un rendez-vous peut réserver un créneau.");
        return etat;
    }

    private static LocalDate dateFacultative(String date) {
        return date.isEmpty() ? null : date(date);
    }

    public void initialiserDemo() throws SQLException {
        base.transaction(c -> {
            if (!CabinetDao.comptes(c).isEmpty()) {
                return null;
            }
            CabinetDao.inserer(c, new Praticien(1, "Dr Lina Benali", "Médecine générale"));
            CabinetDao.inserer(c, new Praticien(2, "Dr Yassine Amrani", "Médecine générale"));
            CabinetDao.inserer(c, new Praticien(3, "Dr Salma Idrissi", "Pédiatrie"));
            CabinetDao.inserer(c, new Patient(1, "Nora El Mansouri", "0600000001", "nora@exemple.test"));
            CabinetDao.inserer(c, new Patient(2, "Adam Berrada", "0600000002", "adam@exemple.test"));
            CabinetDao.inserer(c, new Patient(3, "Maya Alaoui", "0600000003", "maya@exemple.test"));
            CabinetDao.inserer(c, new Patient(4, "Samir Tazi", "0600000004", "samir@exemple.test"));
            CabinetDao.inserer(c, new Patient(5, "Inès Chraïbi", "0600000005", "ines@exemple.test"));
            creerCompteDemo(c, "admin", "AdminDemo21!", ADMINISTRATEUR, null);
            creerCompteDemo(c, "secretariat", "SecreDemo21!", SECRETAIRE, null);
            creerCompteDemo(c, "lina.benali", "LinaDemo27!", PRATICIEN, 1);
            creerCompteDemo(c, "yassine.amrani", "YassineDemo27!", PRATICIEN, 2);
            for (int p = 1; p <= 3; p++) {
                for (int j = 1; j <= 5; j++) {
                    CabinetDao.enregistrer(c, new Horaire(null, p, DayOfWeek.of(j), LocalTime.of(8, 0), LocalTime.of(17, 0)));
                }
            }
            LocalDate jour = LocalDate.now();
            while (jour.getDayOfWeek().getValue() > 5) {
                jour = jour.plusDays(1);
            }
            for (int d = 0; d < 12; d++) {
                LocalDate date = jour.plusDays(d);
                if (date.getDayOfWeek().getValue() <= 5) {
                    for (int heure = 9; heure <= 15; heure++) {
                        int praticien = (heure - 9) % 3 + 1;
                        var debut = date.atTime(heure, heure % 2 == 0 ? 30 : 0);
                        CabinetDao.inserer(c, new Creneau(null, praticien, debut, debut.plusMinutes(30), DISPONIBLE));
                    }
                }
            }
            String[] motifs = {"Première consultation", "Rendez-vous de suivi", "Bilan annuel",
                    "Renouvellement de dossier", "Consultation de contrôle"};
            for (int i = 1; i <= motifs.length; i++) {
                AgendaService.reserver(c, i, i, motifs[i - 1]);
            }
            AgendaService.terminer(c, 1, 1, CLOTURE);
            AgendaService.terminer(c, 5, null, ANNULE);
            AgendaService.reserver(c, 1, 8, "Rendez-vous de suivi");
            return null;
        });
    }

    private static void creerCompteDemo(Connection c, String login, String motDePasse, Role role, Integer praticien)
            throws SQLException {
        CabinetDao.enregistrer(c, new Compte(new Utilisateur(null, login, role, praticien, true),
                MotsDePasse.encoder(motDePasse)));
    }
}
