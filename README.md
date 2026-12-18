# Aura Events

Aura Events is a JavaFX desktop application for event planning, staff and client management, ticket sales, attendance, and finance. Managers oversee operations and run six filterable reports. Organizers plan assigned events and manage vendor bookings. Employees sell and reprint QR tickets and confirm attendance. Accountants review financial results and record client payments.

JavaFX 21.0.6 views and controllers use Java models and DAOs. The DAOs access PostgreSQL through JDBC 42.7.15. JasperReports 7.1.1 renders report and ticket previews, PDFs, and printable documents, and ZXing 3.5.4 generates ticket QR codes. Production code and resources are under `src/main`, database definitions and diagrams are under `submission/database`, and account and permission setup files are under `setup`.

## Prerequisites

- JDK 21. Set `JAVA_HOME` to the JDK and confirm `java -version` reports version 21.
- PostgreSQL 18 and access to `psql`. Add PostgreSQL's `bin` directory to PATH or invoke `psql.exe` from there.
- Internet access on the first build. The Maven Wrapper downloads Maven, JavaFX, and the PostgreSQL JDBC driver. IntelliJ IDEA is optional.

Run the following PowerShell commands from the project folder. Choose a new database and role name if these names already exist. Use your own local PostgreSQL administrator during setup.

## 1. Create and import the database

```powershell
createdb -h localhost -U postgres auraevents
psql -h localhost -U postgres -d auraevents -v ON_ERROR_STOP=1 -f submission/database/AuraEvents.sql
```

Import the full SQL into an empty database. It creates the historical seed records. Run the separate provisioning step before signing in. For an existing database, follow the version-specific [database migration notes](submission/database/README.md).

## 2. Provision the four application accounts

In a Windows Terminal or PowerShell window, set the administrator connection. When prompted, supply your database administrator password, then choose or obtain the four application passwords privately.

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/auraevents'
$env:DB_USER = 'postgres'
$secret = Read-Host 'PostgreSQL administrator password' -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
Remove-Variable secret

.\mvnw.cmd '-Dmaven.test.skip=true' compile dependency:copy-dependencies
javac -cp 'target/classes;target/dependency/*' -d target/setup setup/ProvisionAccounts.java
java -cp 'target/setup;target/classes;target/dependency/*' ProvisionAccounts auraevents
Remove-Item Env:DB_PASSWORD
```

Use a real terminal for the hidden password prompts. The database name argument must match the connected database. Provisioning installs the accounts with salted PBKDF2 hashes in one transaction. A repeat on a correctly provisioned database leaves the existing passwords and profiles intact. A partial installation, unexpected seed records, or conflicting IDs require investigation before retrying. Provisioning runs only when you invoke the command.

| Workspace | Application account | Sign-in ID |
|---|---|---|
| Manager | Raneem Shehadeh | `1234567890` |
| Employee | Lana Shouli | `1234567891` |
| Organizer | Yasmeen Arafat | `1234567892` |
| Accountant | Nagham Dwikat | `1234567893` |

## 3. Create the restricted PostgreSQL login

Use the database owner for these commands. The script creates a dedicated role and grants schema, table, view, sequence, and locking access for the application. Use a new role name on a shared server.

```powershell
psql -h localhost -U postgres -d auraevents -v app_role=aura_app -f setup/ApplicationRole.sql
psql -h localhost -U postgres -d auraevents -c '\password aura_app'
```

The second command prompts for the restricted role's database password without putting it in shell history. Use this password for **DB_PASSWORD**. It is separate from the four application passwords.

## 4. Run the application

```powershell
$env:DB_URL = 'jdbc:postgresql://localhost:5432/auraevents'
$env:DB_USER = 'aura_app'
$secret = Read-Host 'Restricted PostgreSQL login password' -AsSecureString
$env:DB_PASSWORD = [System.Net.NetworkCredential]::new('', $secret).Password
Remove-Variable secret
.\mvnw.cmd javafx:run
```

In IntelliJ, open the folder containing `pom.xml`, load the Maven project, and select JDK 21 for the project and Maven runner. Create a local Maven Run Configuration for `javafx:run` with the project directory as its working directory. Set `DB_URL`, `DB_USER`, and `DB_PASSWORD` in that configuration. Keep **Store as project file** disabled. Use the official ID and its privately provisioned password on the JavaFX sign-in screen.

- **Connection error**. Check that PostgreSQL is running and verify the host, port, database name, and restricted database credentials. IntelliJ launches with the environment of its Run Configuration.
- **Invalid ID or password**. Verify that you imported and provisioned the database named in `DB_URL`. Use the application's account password on the sign-in screen.
- **Permission denied**. Run the role script on the target database using its owner and confirm that `DB_USER` names that role.
- **JavaFX dependency error**. Reload the Maven project and confirm both the project SDK and Maven runner use JDK 21.

If you have the private local test suite and its POM, run `.\mvnw.cmd -f pom.local-tests.xml clean verify`. Keep credentials and local Run Configurations private.

License — [MIT](LICENSE).
