package fr.medagenda.service;

import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.PBEKeySpec;
import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Base64;

final class MotsDePasse {
    private static final int ITERATIONS = 600_000;
    private static final SecureRandom ALEA = new SecureRandom();

    private MotsDePasse() {}

    static String encoder(String motDePasse) {
        Validation.exiger(motDePasse.length() >= 8 && motDePasse.length() <= 128,
                "Le mot de passe doit contenir entre 8 et 128 caractères.");
        byte[] sel = new byte[16];
        ALEA.nextBytes(sel);
        var base64 = Base64.getEncoder();
        return base64.encodeToString(sel) + ":" + base64.encodeToString(derive(motDePasse, sel));
    }

    static boolean verifier(String motDePasse, String secret) {
        if (motDePasse.length() > 128) {
            return false;
        }
        String[] morceaux = secret.split(":");
        var base64 = Base64.getDecoder();
        return MessageDigest.isEqual(derive(motDePasse, base64.decode(morceaux[0])), base64.decode(morceaux[1]));
    }

    private static byte[] derive(String motDePasse, byte[] sel) {
        var spec = new PBEKeySpec(motDePasse.toCharArray(), sel, ITERATIONS, 256);
        try {
            return SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).getEncoded();
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("Protection des mots de passe indisponible.", e);
        } finally {
            spec.clearPassword();
        }
    }
}
