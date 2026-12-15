package fr.medagenda.dao;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public final class Base implements AutoCloseable {
    private final String url;
    private final boolean mysql;
    private final Connection ancrage;

    public Base(String url) throws SQLException, IOException {
        this.url = url;
        mysql = url.startsWith("jdbc:mysql:");
        String fichierSchema = mysql ? "/schema-mysql.sql" : "/schema.sql";
        ancrage = ouvrir();
        try (var schema = Objects.requireNonNull(Base.class.getResourceAsStream(fichierSchema))) {
            for (String instruction : new String(schema.readAllBytes(), StandardCharsets.UTF_8).split(";")) {
                if (!instruction.isBlank()) {
                    modifier(ancrage, instruction);
                }
            }
        } catch (SQLException | IOException | RuntimeException e) {
            ancrage.close();
            throw e;
        }
    }

    @Override
    public void close() throws SQLException {
        ancrage.close();
    }

    private Connection ouvrir() throws SQLException {
        if (mysql) {
            String utilisateur = System.getenv("MEDAGENDA_DB_USER");
            String motDePasse = System.getenv("MEDAGENDA_DB_PASSWORD");
            if (utilisateur == null || utilisateur.isBlank() || motDePasse == null || motDePasse.isEmpty()) {
                throw new SQLException("Définissez MEDAGENDA_DB_USER et MEDAGENDA_DB_PASSWORD pour MySQL.");
            }
            return DriverManager.getConnection(url, utilisateur, motDePasse);
        }
        return DriverManager.getConnection(url, "sa", "");
    }

    @FunctionalInterface
    public interface Operation<T> {
        T executer(Connection connexion) throws SQLException;
    }

    @FunctionalInterface
    public interface Lecture<T> {
        T lire(ResultSet resultat) throws SQLException;
    }

    public <T> T lire(Operation<T> operation) throws SQLException {
        try (var connexion = ouvrir()) {
            connexion.setTransactionIsolation(Connection.TRANSACTION_REPEATABLE_READ);
            connexion.setAutoCommit(false);
            return operation.executer(connexion);
        }
    }

    public synchronized <T> T transaction(Operation<T> operation) throws SQLException {
        try (var connexion = ouvrir()) {
            connexion.setAutoCommit(false);
            try {
                T resultat = operation.executer(connexion);
                connexion.commit();
                return resultat;
            } catch (SQLException | RuntimeException erreur) {
                try {
                    connexion.rollback();
                } catch (SQLException rollback) {
                    erreur.addSuppressed(rollback);
                }
                throw erreur;
            }
        }
    }

    public static <T> List<T> requete(Connection c, String sql, Lecture<T> lecture, Object... parametres)
            throws SQLException {
        try (var requete = preparer(c, sql, parametres); var resultat = requete.executeQuery()) {
            List<T> lignes = new ArrayList<>();
            while (resultat.next()) {
                lignes.add(lecture.lire(resultat));
            }
            return lignes;
        }
    }

    public static int modifier(Connection c, String sql, Object... parametres) throws SQLException {
        try (var requete = preparer(c, sql, parametres)) {
            return requete.executeUpdate();
        }
    }

    private static PreparedStatement preparer(Connection c, String sql, Object... parametres) throws SQLException {
        var requete = c.prepareStatement(sql);
        try {
            for (int i = 0; i < parametres.length; i++) {
                requete.setObject(i + 1, parametres[i]);
            }
            return requete;
        } catch (SQLException e) {
            requete.close();
            throw e;
        }
    }

    static int prochainId(Connection c, String table) throws SQLException {
        int maximum = requete(c, "SELECT COALESCE(MAX(id), 0) FROM " + table, r -> r.getInt(1)).getFirst();
        if (maximum == Integer.MAX_VALUE) {
            throw new IllegalArgumentException("Plus aucun identifiant disponible.");
        }
        return maximum + 1;
    }
}
