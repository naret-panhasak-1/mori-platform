-- Granular back-office permissions. NULL means "use the defaults of the user's role".
-- A comma-separated list of permission names overrides the defaults for ADMIN, OUTLET_MANAGER and OUTLET_STAFF.
-- SUPER_ADMIN always has every permission regardless of this column.
ALTER TABLE users ADD COLUMN permissions VARCHAR(500);
