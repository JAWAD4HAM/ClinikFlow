package fr.medagenda;

import fr.medagenda.dao.Base;
import fr.medagenda.network.Action;
import fr.medagenda.network.Client;
import fr.medagenda.network.Serveur;
import fr.medagenda.service.CabinetService;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.net.InetAddress;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.SQLException;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static fr.medagenda.network.Action.*;
import static org.junit.jupiter.api.Assertions.*;

class MedAgendaTest {
    @TempDir Path dossier;
    private Base base;
    private Serveur serveur;
    private Thread reception;
    private String url;

    @BeforeEach
    void demarrer() throws Exception {
        url = "jdbc:h2:file:" + dossier.resolve("cabinet");
        base = new Base(url);
        var cabinet = new CabinetService(base);
        cabinet.initialiserDemo();
        serveur = new Serveur(cabinet, InetAddress.getLoopbackAddress(), 0);
        reception = Thread.startVirtualThread(() -> {
            try {
                serveur.servir();
            } catch (IOException e) {
                throw new AssertionError(e);
            }
        });
    }

    @AfterEach
    void arreter() throws Exception {
        if (serveur != null) {
            serveur.close();
            reception.join(3000);
        }
        if (base != null) {
            base.close();
        }
    }

    @Test
    void deuxReservationsSimultaneesUneSeuleGagne() throws Exception {
        try (var premier = secretaire(); var second = secretaire(); var taches = Executors.newFixedThreadPool(2)) {
            String creneau = disponibles(premier).getFirst().getFirst();
            var prets = new CountDownLatch(2);
            var depart = new CountDownLatch(1);
            var a = taches.submit(() -> reserverEnsemble(premier, creneau, "1", prets, depart));
            var b = taches.submit(() -> reserverEnsemble(second, creneau, "2", prets, depart));
            boolean simultanes = prets.await(5, TimeUnit.SECONDS);
            depart.countDown();
            assertTrue(simultanes);
            assertNotEquals(a.get(5, TimeUnit.SECONDS), b.get(5, TimeUnit.SECONDS));
            assertEquals(1L, occupations(creneau));
        }
    }

    @Test
    void annulationRetireDeLagendaActifEtLibereLeCreneau() throws Exception {
        try (var secretaire = secretaire()) {
            String creneau = disponibles(secretaire).getFirst().getFirst();
            secretaire.appeler(RESERVER, "1", creneau, "Accueil");
            String id = agenda(secretaire, "", "", "", "", "ACTIFS").stream()
                    .filter(l -> l.get(5).equals("Accueil")).findFirst().orElseThrow().getFirst();
            secretaire.appeler(ANNULER, id);
            assertTrue(agenda(secretaire, "", "", "", "", "").stream().noneMatch(l -> l.getFirst().equals(id)));
            assertTrue(agenda(secretaire, "", "", "", "", "ANNULE").stream().anyMatch(l -> l.getFirst().equals(id)));
            assertTrue(disponibles(secretaire).stream().anyMatch(l -> l.getFirst().equals(creneau)));
            secretaire.appeler(RESERVER, "2", creneau, "Rendez-vous réattribué");
            assertEquals(1L, occupations(creneau));
        }
    }

    @Test
    void csvSignaleLaDateInvalideEtAnnuleLimportEntier() throws Exception {
        try (var secretaire = secretaire()) {
            String contenu = """
                    id,patientId,creneauId,praticienId,debut,fin,motifAdministratif,statut
                    101,1,10001,1,2027-02-08T08:15,2027-02-08T08:30,Suivi,CONFIRME
                    102,1,10002,1,2027-02-30T09:00,2027-02-08T09:30,Suivi,CONFIRME
                    """;
            var erreur = assertThrows(IllegalArgumentException.class, () -> secretaire.appeler(CSV_IMPORTER, "AGENDA", contenu));
            assertTrue(erreur.getMessage().contains("Ligne 3"));
            assertTrue(erreur.getMessage().contains("Date invalide"));
            assertEquals(0L, occupations("10001"));
        }
    }

    @Test
    void chaqueRoleRespecteLesAccesEtLePerimetreDuPraticien() throws Exception {
        try (var secretaire = secretaire(); var praticien = connecter("praticien", "PratiDemo21!");
             var autrePraticien = connecter("praticien2", "PratiDemo22!"); var admin = admin()) {
            var premiers = agenda(praticien, "", "", "2", "", "TOUS");
            var seconds = agenda(autrePraticien, "", "", "1", "", "TOUS");
            assertFalse(premiers.isEmpty());
            assertFalse(seconds.isEmpty());
            assertTrue(premiers.stream().allMatch(l -> l.get(4).equals("Dr Lina Benali")));
            assertTrue(seconds.stream().allMatch(l -> l.get(4).equals("Dr Yassine Amrani")));
            assertFalse(premiers.getFirst().get(7).isBlank());
            var annules = agenda(autrePraticien, "", "", "", "", "ANNULE");
            assertFalse(annules.isEmpty());
            assertTrue(annules.stream().allMatch(l -> l.get(7).isEmpty() && l.get(8).isEmpty()));
            String consultationAutre = seconds.stream().filter(l -> l.get(6).equals("CONFIRME")).findFirst().orElseThrow().getFirst();
            refus(praticien, CLOTURER, consultationAutre);
            autrePraticien.appeler(CLOTURER, consultationAutre);
            assertTrue(agenda(autrePraticien, "", "", "", "", "CLOTURE").stream()
                    .anyMatch(l -> l.getFirst().equals(consultationAutre)));
            refus(praticien, PATIENTS, "");
            refus(praticien, CSV_EXPORTER, "AGENDA");
            refus(praticien, RESERVER, "1", "1", "Motif");
            refus(secretaire, COMPTES);
            refus(secretaire, HORAIRES);
            refus(secretaire, CSV_IMPORTER, "PRATICIENS", "");
            refus(admin, PATIENTS, "");
            refus(admin, CSV_EXPORTER, "PATIENTS");
            refus(admin, AGENDA, "", "", "", "", "");
            assertFalse(admin.appeler(COMPTES).isEmpty());
            assertThrows(IllegalArgumentException.class, () -> connecter("praticien", "mot de passe faux"));
        }
    }

    @Test
    void echecDuDeplacementConserveLancienneReservation() throws Exception {
        try (var secretaire = secretaire()) {
            var confirmes = agenda(secretaire, "", "", "", "", "CONFIRME");
            var aDeplacer = confirmes.getFirst();
            String occupe = base.lire(c -> Base.requete(c, "SELECT creneau_id FROM RendezVous WHERE id=?",
                    r -> r.getString(1), confirmes.get(1).getFirst()).getFirst());
            assertThrows(IllegalArgumentException.class, () -> secretaire.appeler(DEPLACER, aDeplacer.getFirst(), occupe));
            assertTrue(agenda(secretaire, "", "", "", "", "CONFIRME").contains(aDeplacer));
            String libre = disponibles(secretaire).getFirst().getFirst();
            secretaire.appeler(DEPLACER, aDeplacer.getFirst(), libre);
            assertEquals(1L, occupations(libre));
        }
    }

    @Test
    void laContrainteSqlInterditUneOccupationEnDouble() throws Exception {
        try (var secretaire = secretaire()) {
            String id = disponibles(secretaire).getFirst().getFirst();
            secretaire.appeler(RESERVER, "1", id, "Réservation");
            assertThrows(SQLException.class, () -> base.transaction(c -> Base.modifier(c,
                    "INSERT INTO RendezVous (id, patient_id, creneau_id, motif, statut) VALUES (?, ?, ?, ?, ?)",
                    1000, 2, Integer.parseInt(id), "Doublon", "CONFIRME")));
            assertEquals(1L, occupations(id));
        }
    }

    @Test
    void importsDemoExportsEtStatistiques() throws Exception {
        try (var secretaire = secretaire(); var admin = admin()) {
            var avant = secretaire.appeler(STATISTIQUES, "2027-02-08", "2027-02-09").getFirst();
            importer(secretaire, "PATIENTS", "patients_demo.csv", "3");
            importer(admin, "PRATICIENS", "praticiens.csv", "2");
            importer(secretaire, "AGENDA", "rendezvous.csv", "3");
            var export = secretaire.appeler(CSV_EXPORTER, "AGENDA").getFirst().getFirst();
            assertTrue(export.contains("\"Suivi, dossier administratif\""));
            assertTrue(admin.appeler(CSV_EXPORTER, "PRATICIENS").getFirst().getFirst().contains("Dr Anas Jabrane"));
            assertTrue(secretaire.appeler(CSV_EXPORTER, "PATIENTS").getFirst().getFirst().contains("Leïla Fassi"));
            var stats = secretaire.appeler(STATISTIQUES, "2027-02-08", "2027-02-09");
            int total = Integer.parseInt(avant.get(0)) + 3;
            int annules = Integer.parseInt(avant.get(2)) + 1;
            assertEquals(total, Integer.parseInt(stats.getFirst().get(0)));
            for (int statut = 1; statut <= 3; statut++) {
                assertEquals(Integer.parseInt(avant.get(statut)) + 1, Integer.parseInt(stats.getFirst().get(statut)));
            }
            assertEquals(100.0 * annules / total, Double.parseDouble(stats.getFirst().get(4)), 0.0001);
            assertEquals(List.of("0", "0", "0", "0", "0.0"),
                    secretaire.appeler(STATISTIQUES, "1900-01-01", "1900-01-02").getFirst());
            assertThrows(IllegalArgumentException.class, () -> importer(secretaire, "PATIENTS", "patients_demo.csv", "3"));
            String cite = "id,nom,telephone,email\n104,\"Test, \"\"Nom\"\"\",0600000104,cite@exemple.test\n";
            assertEquals("1", secretaire.appeler(CSV_IMPORTER, "PATIENTS", cite).getFirst().getFirst());
            assertTrue(secretaire.appeler(CSV_EXPORTER, "PATIENTS").getFirst().getFirst()
                    .contains("\"Test, \"\"Nom\"\"\""));
        }
    }

    @Test
    void validationEtHorairesProtegentLesCreneaux() throws Exception {
        try (var admin = admin(); var secretaire = secretaire()) {
            refus(secretaire, PATIENT_ENREGISTRER, "", "Patient test", "abcd", "test@exemple.test");
            refus(secretaire, PATIENT_ENREGISTRER, "", "Patient test", "0600000000", "adresse invalide");
            secretaire.appeler(PATIENT_ENREGISTRER, "", "Patient test", "+212 600 000 000", "nouveau@exemple.test");
            String id = secretaire.appeler(PATIENTS, "Patient test").getFirst().getFirst();
            secretaire.appeler(PATIENT_ENREGISTRER, id, "Patient modifié", "0600000000", "nouveau@exemple.test");
            assertEquals(id, secretaire.appeler(PATIENTS, "modifié").getFirst().getFirst());
            refus(admin, CRENEAU_CREER, "1", "2027-02-08", "07:00", "07:30", "DISPONIBLE");
            admin.appeler(CRENEAU_CREER, "1", "2027-02-08", "16:10", "16:40", "DISPONIBLE");
            refus(admin, CRENEAU_CREER, "1", "2027-02-08", "16:30", "16:50", "DISPONIBLE");
            var s = admin.appeler(CRENEAUX, "2027-02-08", "2027-02-08", "1").stream()
                    .filter(l -> l.get(3).equals("2027-02-08T16:10")).findFirst().orElseThrow();
            admin.appeler(CRENEAU_ETAT, s.getFirst(), "INDISPONIBLE");
            refus(secretaire, RESERVER, id, s.getFirst(), "Blocage");
        }
    }

    @Test
    void desactivationBloqueAussiUneSessionOuverte() throws Exception {
        try (var admin = admin(); var sec = secretaire()) {
            var compte = admin.appeler(COMPTES).stream().filter(a -> a.get(1).equals("secretariat")).findFirst().orElseThrow();
            admin.appeler(COMPTE_ENREGISTRER, compte.getFirst(), "secretariat", "", "SECRETAIRE", "", "false");
            var erreur = assertThrows(IllegalArgumentException.class, () -> sec.appeler(PATIENTS, ""));
            assertTrue(erreur.getMessage().contains("Session expirée"));
            assertThrows(IllegalArgumentException.class, this::secretaire);
        }
    }

    @Test
    void donneesConserveesApresFermeture() throws Exception {
        try (var secretaire = secretaire()) {
            secretaire.appeler(PATIENT_ENREGISTRER, "", "Test persistance", "0600000000", "test@exemple.test");
        }
        arreter();
        serveur = null;
        base = null;
        try (var relue = new Base(url)) {
            var cabinet = new CabinetService(relue);
            cabinet.initialiserDemo();
            var session = cabinet.connecter("secretariat", "SecreDemo21!");
            assertEquals(1, cabinet.executer(session, PATIENTS, List.of("Test persistance")).size());
        }
    }

    private static void importer(Client client, String type, String fichier, String nombre) throws IOException {
        var contenu = Files.readString(Path.of("demo", fichier));
        assertEquals(nombre, client.appeler(CSV_IMPORTER, type, contenu).getFirst().getFirst());
    }

    private static void refus(Client client, Action action, String... arguments) {
        assertThrows(IllegalArgumentException.class, () -> client.appeler(action, arguments));
    }

    private static boolean reserverEnsemble(Client client, String creneau, String patient,
                                            CountDownLatch prets, CountDownLatch depart) throws Exception {
        prets.countDown();
        assertTrue(depart.await(5, TimeUnit.SECONDS));
        try {
            client.appeler(RESERVER, patient, creneau, "Réservation concurrente");
            return true;
        } catch (IllegalArgumentException e) {
            assertTrue(e.getMessage().contains("plus disponible"));
            return false;
        }
    }

    private Client secretaire() throws IOException { return connecter("secretariat", "SecreDemo21!"); }

    private Client admin() throws IOException { return connecter("admin", "AdminDemo21!"); }

    private Client connecter(String login, String secret) throws IOException {
        return new Client(InetAddress.getLoopbackAddress().getHostAddress(), serveur.port(), login, secret);
    }

    private static List<List<String>> agenda(Client client, String... filtres) throws IOException {
        return client.appeler(AGENDA, filtres);
    }

    private static List<List<String>> disponibles(Client client) throws IOException {
        return client.appeler(CRENEAUX, "", "", "");
    }

    private long occupations(String creneau) throws SQLException {
        return base.lire(c -> Base.requete(c, "SELECT COUNT(*) FROM RendezVous WHERE creneau_id=? AND statut='CONFIRME'",
                r -> r.getLong(1), Integer.parseInt(creneau)).getFirst());
    }
}
