CREATE TABLE IF NOT EXISTS customers (
    username varchar(255) PRIMARY KEY,
    name VARCHAR(255) NOT NULL,
    email VARCHAR(255) NOT NULL UNIQUE
);