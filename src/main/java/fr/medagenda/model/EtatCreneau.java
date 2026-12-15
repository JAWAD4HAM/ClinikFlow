package fr.medagenda.model;

public enum EtatCreneau {
    DISPONIBLE("Disponible"), RESERVE("Réservé"), INDISPONIBLE("Indisponible");

    private final String libelle;

    EtatCreneau(String libelle) {
        this.libelle = libelle;
    }

    @Override
    public String toString() {
        return libelle;
    }
}
