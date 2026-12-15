package fr.medagenda.model;

public enum StatutRendezVous {
    CONFIRME("Confirmé"), ANNULE("Annulé"), CLOTURE("Clôturé");

    private final String libelle;

    StatutRendezVous(String libelle) {
        this.libelle = libelle;
    }

    @Override
    public String toString() {
        return libelle;
    }
}
