package fr.medagenda.model;

public record Utilisateur(Integer id, String identifiant, Role role, Integer praticienId, boolean actif) {}
