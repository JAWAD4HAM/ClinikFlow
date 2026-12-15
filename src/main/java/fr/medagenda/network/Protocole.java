package fr.medagenda.network;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

final class Protocole {
    private static final int MAX_OCTETS = 8 * 1024 * 1024;
    private static final int MAX_LIGNES = 100_000;
    private static final int MAX_CHAMPS = 16;

    private Protocole() {}

    static void lireReponse(DataInputStream entree, List<List<String>> lignes) throws IOException {
        int nombre = entree.readInt();
        verifier(nombre >= 0 && nombre <= MAX_LIGNES, "Nombre de lignes invalide.");
        lireLignes(entree, lignes, nombre, MAX_CHAMPS);
    }

    static List<String> lireRequete(DataInputStream entree) throws IOException {
        int nombre = entree.readInt();
        verifier(nombre == 1, "Une requête doit contenir une ligne.");
        List<List<String>> lignes = new ArrayList<>(1);
        lireLignes(entree, lignes, nombre, MAX_CHAMPS);
        return lignes.getFirst();
    }

    private static void lireLignes(DataInputStream entree, List<List<String>> lignes, int nombre, int maxChamps)
            throws IOException {
        int budget = MAX_OCTETS;
        for (int i = 0; i < nombre; i++) {
            int champs = entree.readInt();
            verifier(champs > 0 && champs <= maxChamps, "Nombre de champs invalide.");
            List<String> ligne = new ArrayList<>(champs);
            for (int j = 0; j < champs; j++) {
                int taille = entree.readInt();
                verifier(taille >= 0 && taille <= budget, "Taille du message invalide.");
                byte[] octets = entree.readNBytes(taille);
                if (octets.length != taille) {
                    throw new EOFException("Message incomplet.");
                }
                ligne.add(StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(octets)).toString());
                budget -= taille;
            }
            lignes.add(ligne);
        }
    }

    static void ecrire(DataOutputStream sortie, List<List<String>> lignes) throws IOException {
        List<List<byte[]>> contenu = lignes.stream().map(ligne -> ligne.stream()
                .map(s -> s.getBytes(StandardCharsets.UTF_8)).toList()).toList();
        verifier(lignes.size() <= MAX_LIGNES && lignes.stream().allMatch(l -> !l.isEmpty() && l.size() <= MAX_CHAMPS)
                        && contenu.stream().flatMap(List::stream).mapToLong(o -> o.length).sum() <= MAX_OCTETS,
                "Le message dépasse les limites du protocole.");
        sortie.writeInt(contenu.size());
        for (var ligne : contenu) {
            sortie.writeInt(ligne.size());
            for (byte[] champ : ligne) {
                sortie.writeInt(champ.length);
                sortie.write(champ);
            }
        }
        sortie.flush();
    }

    private static void verifier(boolean valide, String message) throws IOException {
        if (!valide) {
            throw new IOException(message);
        }
    }
}
