package fr.medagenda.model;

import java.time.DayOfWeek;
import java.time.LocalTime;

public record Horaire(Integer id, Integer praticienId, DayOfWeek jour, LocalTime debut, LocalTime fin) {}
