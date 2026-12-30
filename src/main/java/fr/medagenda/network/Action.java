package fr.medagenda.network;

import fr.medagenda.model.Role;

import java.util.Set;

import static fr.medagenda.model.Role.*;

public enum Action {
    CONNEXION(2, false),
    PATIENTS(1, false, SECRETAIRE),
    PATIENT_ENREGISTRER(4, true, SECRETAIRE),
    PRATICIENS(0, false, SECRETAIRE, ADMINISTRATEUR),
    PRATICIEN_ENREGISTRER(3, true, ADMINISTRATEUR),
    COMPTES(0, false, ADMINISTRATEUR),
    COMPTE_ENREGISTRER(6, true, ADMINISTRATEUR),
    HORAIRES(0, false, ADMINISTRATEUR),
    HORAIRE_ENREGISTRER(5, true, ADMINISTRATEUR),
    HORAIRE_SUPPRIMER(1, true, ADMINISTRATEUR),
    CRENEAUX(3, false, SECRETAIRE, ADMINISTRATEUR),
    CRENEAU_CREER(5, true, ADMINISTRATEUR),
    CRENEAU_ETAT(2, true, ADMINISTRATEUR),
    AGENDA(5, false, SECRETAIRE, PRATICIEN),
    RESERVER(3, true, SECRETAIRE),
    DEPLACER(2, true, SECRETAIRE),
    ANNULER(1, true, SECRETAIRE),
    CLOTURER(1, true, PRATICIEN),
    STATUT_RENDEZ_VOUS(2, true, PRATICIEN),
    STATISTIQUES(2, false, SECRETAIRE),
    CSV_IMPORTER(2, true, SECRETAIRE, ADMINISTRATEUR),
    CSV_EXPORTER(1, false, SECRETAIRE, ADMINISTRATEUR);

    private final int arguments;
    private final boolean ecriture;
    private final Set<Role> roles;

    Action(int arguments, boolean ecriture, Role... roles) {
        this.arguments = arguments;
        this.ecriture = ecriture;
        this.roles = Set.of(roles);
    }

    public int arguments() { return arguments; }
    public boolean ecriture() { return ecriture; }
    public boolean autorise(Role role) { return roles.contains(role); }
}
