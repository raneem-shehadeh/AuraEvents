-- Run as the schema owner in the application database after provisioning.
-- Supply a new, dedicated role with psql -v app_role=aura_app.
\set ON_ERROR_STOP on
SELECT current_database() AS app_database \gset
BEGIN;
CREATE ROLE :"app_role" LOGIN NOSUPERUSER NOCREATEDB NOCREATEROLE NOREPLICATION NOBYPASSRLS;
GRANT CONNECT ON DATABASE :"app_database" TO :"app_role";
GRANT USAGE ON SCHEMA aura_events TO :"app_role";
GRANT SELECT ON ALL TABLES IN SCHEMA aura_events TO :"app_role";
-- Table-level UPDATE on catalog tables also permits the DAO's explicit catalog write lock.
GRANT INSERT (first_name,last_name,email,phone,hire_date,role,is_active,password_hash),
    UPDATE (first_name,last_name,email,phone,hire_date,role,is_active)
    ON aura_events."user" TO :"app_role";
GRANT INSERT, UPDATE ON aura_events.venue, aura_events.speaker,
    aura_events.dj, aura_events.food TO :"app_role";
GRANT INSERT, UPDATE, DELETE ON aura_events.client, aura_events.event, aura_events.event_speaker,
    aura_events.event_dj, aura_events.event_food TO :"app_role";
GRANT INSERT, UPDATE (check_in_time) ON aura_events.ticket TO :"app_role";
GRANT USAGE ON ALL SEQUENCES IN SCHEMA aura_events TO :"app_role";
COMMIT;
