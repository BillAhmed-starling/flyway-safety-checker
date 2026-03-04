-- Create the application user with full privileges
-- The safetycheck database is already created by Testcontainers via POSTGRES_DB
CREATE USER appuser WITH PASSWORD 'apppassword' SUPERUSER;
GRANT ALL PRIVILEGES ON DATABASE safetycheck TO appuser;
