package fr.medagenda.model;

import java.time.LocalDateTime;

public record Creneau(Integer id, Integer praticienId, LocalDateTime debut, LocalDateTime fin, EtatCreneau etat) {}
