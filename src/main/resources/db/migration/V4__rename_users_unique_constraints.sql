ALTER TABLE users RENAME CONSTRAINT users_email_key TO unique_users_email;
ALTER TABLE users RENAME CONSTRAINT users_phone_number_key TO unique_users_phone_number;