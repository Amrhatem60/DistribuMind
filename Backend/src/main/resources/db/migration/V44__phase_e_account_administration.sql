INSERT INTO roles(name) VALUES ('SUPER_ADMIN') ON CONFLICT (name) DO NOTHING;

ALTER TABLE users ADD COLUMN activation_pending boolean NOT NULL DEFAULT false;
