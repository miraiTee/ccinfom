-- ============================================================================
-- GROUP 10: EDSA TRAFFIC MONITORING
-- Roles and initial staff accounts
-- ============================================================================
-- Runs once, right after the creation script.
-- Authorization is handled by MySQL accounts and roles, not an app-side user table.
-- Safe to rerun: roles are IF NOT EXISTS and account passwords are reset each run.
--
-- The initial accounts below start with the class passwords written in this file.
-- This is for class use only. Change them after setup, for example:
--   ALTER USER 'edsa_admin1'@'localhost' IDENTIFIED BY 'a_real_password';
--
-- Roles (prefixed with edsa_ so they can't clash with other projects' roles)
--   edsa_admin       manages staff accounts only
--   edsa_operator    reads everything; enters counting periods and classified counts
--   edsa_supervisor  all data changes (points, devices, calibration, deletes, reopening)
-- ============================================================================

CREATE ROLE IF NOT EXISTS 'edsa_operator', 'edsa_supervisor', 'edsa_admin';

-- operator
GRANT SELECT                 ON G10_edsatraffic.*           TO 'edsa_operator';
GRANT INSERT, UPDATE         ON G10_edsatraffic.countperiod TO 'edsa_operator';
GRANT INSERT, UPDATE, DELETE ON G10_edsatraffic.vehcount    TO 'edsa_operator';

-- supervisor
GRANT SELECT, INSERT, UPDATE, DELETE ON G10_edsatraffic.* TO 'edsa_supervisor';

-- admin (account management only, plus read access for the staff list)
GRANT CREATE USER, ROLE_ADMIN ON *.*                 TO 'edsa_admin';
GRANT SELECT                  ON G10_edsatraffic.*   TO 'edsa_admin';
GRANT SELECT                  ON mysql.default_roles TO 'edsa_admin';

-- Initial staff accounts
CREATE USER IF NOT EXISTS 'edsa_operator1'@'localhost'   IDENTIFIED BY 'Op3#12345';
CREATE USER IF NOT EXISTS 'edsa_supervisor1'@'localhost' IDENTIFIED BY 'Su4ah#12345';
CREATE USER IF NOT EXISTS 'edsa_admin1'@'localhost'      IDENTIFIED BY '';

-- If an account already existed, reset it to the passwords above.
ALTER USER 'edsa_operator1'@'localhost'   IDENTIFIED BY 'Op3#12345';
ALTER USER 'edsa_supervisor1'@'localhost' IDENTIFIED BY 'Su4ah#12345';
ALTER USER 'edsa_admin1'@'localhost'      IDENTIFIED BY 'Endmin#12345';

GRANT 'edsa_operator'   TO 'edsa_operator1'@'localhost';
GRANT 'edsa_supervisor' TO 'edsa_supervisor1'@'localhost';
GRANT 'edsa_admin'      TO 'edsa_admin1'@'localhost';

-- Without this the role is not active when the person logs in.
SET DEFAULT ROLE 'edsa_operator'   TO 'edsa_operator1'@'localhost';
SET DEFAULT ROLE 'edsa_supervisor' TO 'edsa_supervisor1'@'localhost';
SET DEFAULT ROLE 'edsa_admin'      TO 'edsa_admin1'@'localhost';Endmin#12345