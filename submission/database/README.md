# Aura Events database submission

| Deliverable | File |
|---|---|
| Approved BCNF schema, views, constraints, triggers, and historical seed data | `AuraEvents.sql` |
| Transactional upgrade from the preceding D1–D11 schema with stored derived columns | `AuraEvents_Validation_Migration.sql` |
| Editable conceptual and logical diagrams | `AuraEvents_Crows_Foot.drawio`, `AuraEvents_UML.drawio`, `Aura Schema.drawio` |

## Fresh installation

Import `AuraEvents.sql` into an empty database with `psql -v ON_ERROR_STOP=1`. The 11 base tables, 11 primary keys, 11 foreign keys, 13 application triggers, and three views form the approved BCNF schema. Payment status and attendance are derived by views. Use the [project setup instructions](../../README.md) to provision the four official application accounts and configure a dedicated PostgreSQL login. The full SQL supplies historical seed records. Provisioning preserves their event ownership, ticket seller attribution, and agreed prices.

Use the migration script only for its documented predecessor after backup. The application runs against PostgreSQL through JDBC. Its Manager Reports screen is reserved for future JasperReports integration.

## Reproducibility verification

The full SQL was imported into an isolated PostgreSQL 18 cluster. Provisioning produced nine users and assigned the next generated ID of 1234567894. A deliberate email conflict rolled back the archives and partial insert. A repeat left the existing accounts and sequence intact. Historical business records and financial totals matched the original seed. All four workspaces signed in and completed representative operations through the restricted database login.
