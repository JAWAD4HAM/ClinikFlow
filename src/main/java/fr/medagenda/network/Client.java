package fr.medagenda.network;

import fr.medagenda.model.Role;

import java.io.*;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.util.ArrayList;
import java.util.List;

public final class Client implements AutoCloseable {
    private final Socket socket = new Socket();
    private final DataInputStream entree;
    private final DataOutputStream sortie;
    private final String identifiant;
    private final Role role;
    private final String nomPraticien;

    public Client(String hote, int port, String login, String secret) throws IOException {
        try {
            socket.connect(new InetSocketAddress(hote, port), 5_000);
            socket.setSoTimeout(20_000);
            entree = new DataInputStream(new BufferedInputStream(socket.getInputStream()));
            sortie = new DataOutputStream(new BufferedOutputStream(socket.getOutputStream()));
            var session = appeler(Action.CONNEXION, login, secret).getFirst();
            identifiant = session.get(0);
            role = Role.valueOf(session.get(1));
            nomPraticien = session.size() > 2 ? session.get(2) : "";
        } catch (IOException | RuntimeException e) {
            close();
            throw e;
        }
    }

    public String identifiant() { return identifiant; }
    public String nomPraticien() { return nomPraticien; }
    public Role role() { return role; }

    public List<List<String>> appeler(Action action, String... arguments) throws IOException {
        var requete = new ArrayList<String>();
        requete.add(action.name());
        requete.addAll(List.of(arguments));
        Protocole.ecrire(sortie, List.of(requete));
        List<List<String>> reponse = new ArrayList<>();
        Protocole.lireReponse(entree, reponse);
        if (reponse.isEmpty()) {
            throw new IOException("Réponse vide.");
        }
        var entete = reponse.removeFirst();
        if (entete.getFirst().equals("ERREUR") && entete.size() == 2) {
            throw new IllegalArgumentException(entete.get(1));
        }
        if (!entete.equals(List.of("OK"))) {
            throw new IOException("Réponse invalide.");
        }
        return reponse;
    }

    @Override
    public void close() throws IOException {
        socket.close();
    }
}
