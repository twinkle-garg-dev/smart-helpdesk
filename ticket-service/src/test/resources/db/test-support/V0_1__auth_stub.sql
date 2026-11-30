-- TEST ONLY. Supabase provides auth.users; a plain PostgreSQL container does not.
-- profiles.id references auth.users(id), so tests need a minimal table with the same name.
CREATE SCHEMA IF NOT EXISTS auth;

CREATE TABLE auth.users (
    id    uuid PRIMARY KEY,
    email text
);
