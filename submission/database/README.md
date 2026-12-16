# Aura Events database submission

| Deliverable | File |
|---|---|
| Approved BCNF schema, views, constraints, triggers, and historical seed data | `AuraEvents.sql` |
| Transactional upgrade from the preceding D1–D11 schema with stored derived columns | `AuraEvents_Validation_Migration.sql` |
| Phone validation migration for existing BCNF databases | `AuraEvents_Phone_Validation_Migration.sql` |
| Editable conceptual and logical diagrams | `AuraEvents_Crows_Foot.drawio`, `AuraEvents_UML.drawio`, `Aura Schema.drawio` |

## Fresh installation

Import `AuraEvents.sql` into an empty database with `psql -v ON_ERROR_STOP=1`. The 11 base tables, 11 primary keys, 11 foreign keys, 13 application triggers, and three views form the approved BCNF schema. Payment status and attendance are derived by views. Use the [project setup instructions](../../README.md) to provision the four official application accounts and configure a dedicated PostgreSQL login. The full SQL supplies historical seed records. Provisioning preserves their event ownership, ticket seller attribution, and agreed prices.

Use the migration scripts only for their documented schema versions after backup. The application runs against PostgreSQL through JDBC. The integrated application on main includes six JasperReports reports in the Manager Reports screen.

## Phone validation migration

Phone numbers must contain 7 to 10 digits, consistent with the Java validation rules.

For existing databases using the BCNF schema, back up the database before executing `AuraEvents_Phone_Validation_Migration.sql`.

The migration updates the shared phone validation function without modifying existing records. It rolls back if any existing phone number violates the updated rule.

Fresh installations use the updated `AuraEvents.sql` and do not require this migration.

The phone validation migration was tested on a disposable PostgreSQL 18 database. All 33 tests passed, covering validation before and after migration, table constraints, and preservation of existing records.

## Reproducibility verification

The full SQL was imported into an isolated PostgreSQL 18 cluster. Provisioning produced nine users and assigned the next generated ID of 1234567894. A deliberate email conflict rolled back the archives and partial insert. A repeat left the existing accounts and sequence intact. Historical business records and financial totals matched the original seed. All four workspaces signed in and completed representative operations through the restricted database login.