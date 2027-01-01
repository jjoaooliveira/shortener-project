-- The code also holds aliases chosen by the user, and UTM parameters make addresses long.
ALTER TABLE resources
    ALTER COLUMN code TYPE VARCHAR(50),
    ALTER COLUMN address TYPE VARCHAR(2048);
