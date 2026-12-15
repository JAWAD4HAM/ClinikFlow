package fr.medagenda.model;

public record RendezVous(Integer id, Integer patientId, Integer creneauId, String motifAdministratif, StatutRendezVous statut) {}
