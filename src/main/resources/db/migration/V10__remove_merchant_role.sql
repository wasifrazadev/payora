-- A merchant is a separate business entity (the merchants table), not a user role.
-- Any user who was given the MERCHANT role during early development becomes a regular user.
UPDATE users SET role = 'USER' WHERE role = 'MERCHANT';

-- Replace the role check so that only the roles the application knows about are allowed.
ALTER TABLE users DROP CONSTRAINT IF EXISTS ck_users_role;

ALTER TABLE users ADD CONSTRAINT ck_users_role CHECK (role IN ('USER', 'ADMIN'));