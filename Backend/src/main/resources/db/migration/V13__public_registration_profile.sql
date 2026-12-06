ALTER TABLE users
    ADD COLUMN IF NOT EXISTS phone varchar(40),
    ADD COLUMN IF NOT EXISTS profile_picture_url varchar(500);
