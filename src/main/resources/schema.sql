CREATE TABLE IF NOT EXISTS Patient (
    id INT PRIMARY KEY CHECK (id > 0),
    nom VARCHAR(120) NOT NULL CHECK (TRIM(nom) <> ''),
    telephone VARCHAR(30) NOT NULL,
    email VARCHAR(254) NOT NULL
);

CREATE TABLE IF NOT EXISTS Praticien (
    id INT PRIMARY KEY CHECK (id > 0),
    nom VARCHAR(120) NOT NULL CHECK (TRIM(nom) <> ''),
    specialite VARCHAR(100) NOT NULL CHECK (TRIM(specialite) <> '')
);

CREATE TABLE IF NOT EXISTS Horaire (
    id INT PRIMARY KEY CHECK (id > 0),
    praticien_id INT NOT NULL REFERENCES Praticien(id),
    jour INT NOT NULL CHECK (jour BETWEEN 1 AND 7),
    debut TIME NOT NULL,
    fin TIME NOT NULL CHECK (fin > debut),
    UNIQUE (praticien_id, jour, debut)
);

CREATE TABLE IF NOT EXISTS Creneau (
    id INT PRIMARY KEY CHECK (id > 0),
    praticien_id INT NOT NULL REFERENCES Praticien(id),
    debut TIMESTAMP NOT NULL,
    fin TIMESTAMP NOT NULL CHECK (fin > debut AND CAST(fin AS DATE) = CAST(debut AS DATE)),
    etat VARCHAR(12) NOT NULL CHECK (etat IN ('DISPONIBLE', 'RESERVE', 'INDISPONIBLE')),
    UNIQUE (praticien_id, debut)
);

CREATE TABLE IF NOT EXISTS RendezVous (
    id INT PRIMARY KEY CHECK (id > 0),
    patient_id INT NOT NULL REFERENCES Patient(id),
    creneau_id INT NOT NULL REFERENCES Creneau(id),
    motif VARCHAR(160) NOT NULL CHECK (TRIM(motif) <> ''),
    statut VARCHAR(8) NOT NULL CHECK (statut IN ('CONFIRME', 'ANNULE', 'CLOTURE')),
    occupation INT GENERATED ALWAYS AS (CASE WHEN statut <> 'ANNULE' THEN creneau_id ELSE NULL END),
    UNIQUE NULLS DISTINCT (occupation)
);

CREATE TABLE IF NOT EXISTS Utilisateur (
    id INT PRIMARY KEY CHECK (id > 0),
    identifiant VARCHAR(40) NOT NULL UNIQUE,
    secret VARCHAR(150) NOT NULL,
    role VARCHAR(14) NOT NULL CHECK (role IN ('SECRETAIRE', 'PRATICIEN', 'ADMINISTRATEUR')),
    praticien_id INT UNIQUE REFERENCES Praticien(id),
    actif BOOLEAN NOT NULL,
    CHECK ((role = 'PRATICIEN' AND praticien_id IS NOT NULL) OR
           (role <> 'PRATICIEN' AND praticien_id IS NULL))
);
