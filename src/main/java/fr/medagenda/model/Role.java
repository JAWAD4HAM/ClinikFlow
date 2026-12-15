package fr.medagenda.model;

public enum Role {
    SECRETAIRE("Secrétaire"), PRATICIEN("Praticien"), ADMINISTRATEUR("Administrateur");

    private final String libelle;

    Role(String libelle) {
        this.libelle = libelle;
    }

    @Override
    public String toString() {
        return libelle;
    }
}
