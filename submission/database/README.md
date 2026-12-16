# Aura Events database submission

| Deliverable | File |
|---|---|
| Approved BCNF schema, views, constraints, triggers, and historical seed data | `AuraEvents.sql` |
| Transactional upgrade from the preceding D1–D11 schema with stored derived columns | `AuraEvents_Validation_Migration.sql` |
| Phone validation migration for existing BCNF databases | `AuraEvents_Phone_Validation_Migration.sql` |
| Email standardization migration (lowercase `@gmail.com` for existing demo records) | `AuraEvents_Email_Standardization_Migration.sql` |
| Employee ID standardization migration (10-digit `user_id`s and identity sequence) | `AuraEvents_Employee_ID_Migration.sql` |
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

## Email and employee ID standardization migrations

For existing BCNF databases, back up the database first and apply the migrations in order:

1. `AuraEvents_Email_Standardization_Migration.sql`: converts existing non-null demo emails in `user`, `client`, and `speaker` to unique lowercase `@gmail.com` addresses without restricting future UI input to Gmail.
2. `AuraEvents_Employee_ID_Migration.sql`: standardizes short `user_id` values to 10-digit integers while preserving official IDs `1234567890–1234567893`, existing 10-digit IDs, historical event/ticket attribution, and the identity sequence high-water mark.

Fresh installations using the updated `AuraEvents.sql` already include these changes and do not require these migrations.

Known limitations: re-running `AuraEvents_Employee_ID_Migration.sql` on an already-migrated database re-applies the sequence restart check; re-running `setup/ProvisionAccounts.java` is verified on fresh installations and may not match migrated legacy databases.

## Reproducibility verification

The full SQL was imported into an isolated PostgreSQL 18 cluster. Provisioning produced nine users and assigned the next generated ID of 1234567894. A deliberate email conflict rolled back the archives and partial insert. A repeat left the existing accounts and sequence intact. Historical business records and financial totals matched the original seed. All four workspaces signed in and completed representative operations through the restricted database login.