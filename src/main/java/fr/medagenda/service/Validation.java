package fr.medagenda.service;

import fr.medagenda.model.Patient;
import fr.medagenda.model.Praticien;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.format.DateTimeParseException;
import java.util.Map;

import static java.time.format.DateTimeFormatter.ISO_LOCAL_DATE;

public final class Validation {
    private Validation() {}

    public static void exiger(boolean condition, String message) {
        if (!condition) {
            throw new IllegalArgumentException(message);
        }
    }

    public static String texte(String valeur, String champ, int max) {
        String texte = valeur.strip();
        exiger(!texte.isEmpty(), "Renseignez le champ « " + champ + " ».");
        exiger(texte.length() <= max, "Le champ « " + champ + " » dépasse " + max + " caractères.");
        exiger(texte.chars().noneMatch(Character::isISOControl),
                "Le champ « " + champ + " » contient un caractère non autorisé.");
        return texte;
    }

    public static Patient patient(Integer id, String nom, String telephone, String email) {
        String numero = texte(telephone, "Téléphone", 30);
        exiger(numero.matches("\\+?[0-9][0-9 .()\\-]*") && numero.replaceAll("[^0-9]", "").length() >= 8
                        && numero.replaceAll("[^0-9]", "").length() <= 15,
                "Saisissez un téléphone valide de 8 à 15 chiffres (par exemple 0612345678).");
        String adresse = texte(email, "E-mail", 254);
        exiger(adresse.matches("[A-Za-z0-9_%+\\-]+(?:\\.[A-Za-z0-9_%+\\-]+)*@"
                        + "(?:[A-Za-z0-9](?:[A-Za-z0-9-]*[A-Za-z0-9])?\\.)+[A-Za-z]{2,}")
                        && adresse.indexOf('@') <= 64,
                "Saisissez une adresse e-mail valide (par exemple nom@exemple.test).");
        return new Patient(id, texte(nom, "Nom", 120), numero, adresse);
    }

    public static Praticien praticien(Integer id, String nom, String specialite) {
        return new Praticien(id, texte(nom, "Nom", 120), texte(specialite, "Spécialité", 100));
    }

    public static int id(String valeur) {
        try {
            int id = Integer.parseInt(valeur);
            if (id > 0) {
                return id;
            }
        } catch (NumberFormatException ignore) {
            // Le même message couvre les identifiants hors plage et mal formés.
        }
        throw new IllegalArgumentException("Identifiant invalide « " + valeur + " ».");
    }

    public static Integer idFacultatif(String valeur) {
        return valeur.isEmpty() ? null : id(valeur);
    }

    public static <T> T trouver(Map<Integer, T> valeurs, int id, String type) {
        T resultat = valeurs.get(id);
        exiger(resultat != null, type + " introuvable (n° " + id + ").");
        return resultat;
    }

    public static <E extends Enum<E>> E choix(Class<E> type, String valeur, String champ) {
        try {
            return Enum.valueOf(type, valeur);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(champ + " invalide « " + valeur + " ».");
        }
    }

    public static boolean booleen(String valeur) {
        exiger(valeur.equals("true") || valeur.equals("false"), "État du compte invalide.");
        return Boolean.parseBoolean(valeur);
    }

    public static LocalDate date(String valeur) {
        try {
            exiger(valeur.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}"), "Date invalide « " + valeur + " » (AAAA-MM-JJ).");
            LocalDate date = LocalDate.parse(valeur, ISO_LOCAL_DATE);
            exiger(date.getYear() > 0, "L’année doit être supérieure à zéro.");
            return date;
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Date invalide « " + valeur + " » (AAAA-MM-JJ).");
        }
    }

    public static LocalTime heure(String valeur) {
        try {
            exiger(valeur.matches("[0-9]{2}:[0-9]{2}"), "Heure invalide « " + valeur + " » (HH:mm).");
            return LocalTime.parse(valeur);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException("Heure invalide « " + valeur + " » (HH:mm).");
        }
    }

    public static LocalDateTime dateHeure(String valeur) {
        exiger(valeur.length() == 16 && valeur.charAt(10) == 'T',
                "Date et heure invalides « " + valeur + " » (AAAA-MM-JJTHH:mm).");
        return LocalDateTime.of(date(valeur.substring(0, 10)), heure(valeur.substring(11)));
    }
}
