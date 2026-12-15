CREATE TABLE IF NOT EXISTS Patient (
    id INT PRIMARY KEY CHECK (id > 0),
    nom VARCHAR(120) NOT NULL CHECK (TRIM(nom) <> ''),
    telephone VARCHAR(30) NOT NULL,
    email VARCHAR(254) NOT NULL
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS Praticien (
    id INT PRIMARY KEY CHECK (id > 0),
    nom VARCHAR(120) NOT NULL CHECK (TRIM(nom) <> ''),
    specialite VARCHAR(100) NOT NULL CHECK (TRIM(specialite) <> '')
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS Horaire (
    id INT PRIMARY KEY CHECK (id > 0),
    praticien_id INT NOT NULL,
    jour INT NOT NULL CHECK (jour BETWEEN 1 AND 7),
    debut TIME NOT NULL,
    fin TIME NOT NULL,
    CHECK (fin > debut),
    FOREIGN KEY (praticien_id) REFERENCES Praticien(id),
    UNIQUE (praticien_id, jour, debut)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS Creneau (
    id INT PRIMARY KEY CHECK (id > 0),
    praticien_id INT NOT NULL,
    debut DATETIME NOT NULL,
    fin DATETIME NOT NULL,
    etat VARCHAR(12) NOT NULL CHECK (etat IN ('DISPONIBLE', 'RESERVE', 'INDISPONIBLE')),
    CHECK (fin > debut AND CAST(fin AS DATE) = CAST(debut AS DATE)),
    FOREIGN KEY (praticien_id) REFERENCES Praticien(id),
    UNIQUE (praticien_id, debut)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS RendezVous (
    id INT PRIMARY KEY CHECK (id > 0),
    patient_id INT NOT NULL,
    creneau_id INT NOT NULL,
    motif VARCHAR(160) NOT NULL CHECK (TRIM(motif) <> ''),
    statut VARCHAR(8) NOT NULL CHECK (statut IN ('CONFIRME', 'ANNULE', 'CLOTURE')),
    occupation INT GENERATED ALWAYS AS (CASE WHEN statut <> 'ANNULE' THEN creneau_id ELSE NULL END),
    FOREIGN KEY (patient_id) REFERENCES Patient(id),
    FOREIGN KEY (creneau_id) REFERENCES Creneau(id),
    UNIQUE (occupation)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;

CREATE TABLE IF NOT EXISTS Utilisateur (
    id INT PRIMARY KEY CHECK (id > 0),
    identifiant VARCHAR(40) NOT NULL UNIQUE,
    secret VARCHAR(150) NOT NULL,
    role VARCHAR(14) NOT NULL CHECK (role IN ('SECRETAIRE', 'PRATICIEN', 'ADMINISTRATEUR')),
    praticien_id INT UNIQUE,
    actif BOOLEAN NOT NULL,
    FOREIGN KEY (praticien_id) REFERENCES Praticien(id),
    CHECK ((role = 'PRATICIEN' AND praticien_id IS NOT NULL) OR
           (role <> 'PRATICIEN' AND praticien_id IS NULL))
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_as_cs;
