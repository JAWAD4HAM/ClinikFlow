package fr.medagenda.network;

import fr.medagenda.dao.Base;
import fr.medagenda.dao.CabinetDao.Compte;
import fr.medagenda.service.CabinetService;
import fr.medagenda.service.Validation;

import java.io.*;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;

public final class Serveur implements AutoCloseable {
    public static final int PORT = 5050;
    private final CabinetService cabinet;
    private final ServerSocket serveur = new ServerSocket();
    private final ExecutorService clients = Executors.newVirtualThreadPerTaskExecutor();
    private final Set<Socket> connexions = ConcurrentHashMap.newKeySet();

    public Serveur(CabinetService cabinet, InetAddress adresse, int port) throws IOException {
        this.cabinet = cabinet;
        try {
            serveur.bind(new InetSocketAddress(adresse, port));
        } catch (IOException e) {
            serveur.close();
            clients.shutdownNow();
            throw e;
        }
    }

    public int port() { return serveur.getLocalPort(); }

    public void servir() throws IOException {
        while (!serveur.isClosed()) {
            Socket socket;
            try {
                socket = serveur.accept();
            } catch (IOException e) {
                if (serveur.isClosed()) {
                    return;
                }
                throw e;
            }
            if (connexions.size() >= 32) {
                socket.close();
                continue;
            }
            connexions.add(socket);
            if (serveur.isClosed()) {
                connexions.remove(socket);
                socket.close();
                return;
            }
            try {
                clients.execute(() -> traiter(socket));
            } catch (RejectedExecutionException e) {
                connexions.remove(socket);
                socket.close();
            }
        }
    }

    private void traiter(Socket socket) {
        try (socket;
             var entree = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
             var sortie = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()))) {
            socket.setSoTimeout(15_000);
            Compte session = null;
            while (!socket.isClosed()) {
                var requete = Protocole.lireRequete(entree);
                List<List<String>> reponse = new ArrayList<>();
                try {
                    Validation.exiger(requete.getFirst().length() <= 32, "Commande trop longue.");
                    Action action = Validation.choix(Action.class, requete.getFirst(), "Commande");
                    var arguments = requete.subList(1, requete.size());
                    Validation.exiger(arguments.size() == action.arguments(), "Nombre de paramètres incorrect.");
                    var champs = action == Action.CSV_IMPORTER ? arguments.subList(0, 1) : arguments;
                    Validation.exiger(champs.stream().allMatch(champ -> champ.length() <= 254), "Paramètre trop long.");
                    reponse.add(List.of("OK"));
                    if (action == Action.CONNEXION) {
                        session = null;
                        socket.setSoTimeout(15_000);
                        session = cabinet.connecter(arguments.get(0), arguments.get(1));
                        var utilisateur = session.utilisateur();
                        reponse.add(List.of(utilisateur.identifiant(), utilisateur.role().name(), cabinet.nomPraticien(utilisateur)));
                        socket.setSoTimeout(0);
                    } else {
                        reponse.addAll(cabinet.executer(session, action, arguments));
                    }
                } catch (IllegalArgumentException e) {
                    reponse = List.of(List.of("ERREUR", e.getMessage()));
                } catch (SQLException e) {
                    System.err.println("Erreur JDBC : " + e.getSQLState() + " — " + e.getMessage());
                    reponse = List.of(List.of("ERREUR", "La base de données n’a pas pu traiter cette opération."));
                }
                Protocole.ecrire(sortie, reponse);
            }
        } catch (EOFException ignore) {
            // Le client a fermé sa connexion.
        } catch (IOException e) {
            if (!serveur.isClosed()) {
                System.err.println("Connexion interrompue : " + e.getMessage());
            }
        } finally {
            connexions.remove(socket);
        }
    }

    @Override
    public void close() throws IOException {
        serveur.close();
        for (Socket socket : connexions) {
            try {
                socket.close();
            } catch (IOException e) {
                System.err.println("Connexion non fermée : " + e.getMessage());
            }
        }
        clients.close();
    }

    public static void main(String[] args) throws Exception {
        InetAddress adresse = InetAddress.getByName(System.getProperty("medagenda.bind", "127.0.0.1"));
        int port = Integer.getInteger("medagenda.port", PORT);
        String url = System.getProperty("medagenda.db",
                System.getenv().getOrDefault("MEDAGENDA_DB_URL", "jdbc:h2:file:./data/medagenda"));
        try (Base base = new Base(url)) {
            CabinetService cabinet = new CabinetService(base);
            cabinet.initialiserDemo();
            try (Serveur serveur = new Serveur(cabinet, adresse, port)) {
                System.out.printf("MedAgenda écoute sur %s:%d.%n", adresse.getHostAddress(), serveur.port());
                serveur.servir();
            }
        }
    }
}
