# Aura Events

Aura Events is a JavaFX desktop application with Manager, Employee, Organizer, and Accountant workspaces. It runs with shared in-memory sample data and requires no PostgreSQL setup or separate JavaFX SDK.

## Run in IntelliJ IDEA

1. Install a **JDK 21** and clone the integrated application.

   ```sh
   git clone --branch main https://github.com/raneem-shehadeh/AuraEvents.git
   ```

2. In IntelliJ IDEA, open the cloned folder as a Maven project using its root `pom.xml`. Wait for Maven to sync. Set the project SDK and Maven Runner JRE to JDK 21. Select the Maven Wrapper in Maven settings if prompted.
3. Open **Run → Edit Configurations**, create a **Maven** configuration named **Aura Events**, select the project root as the working directory, and enter `javafx:run` in the goal field. The Maven plugin selects the modular entry point `org.example.event.AuraEventsApplication`.
4. In that configuration, set the four environment variables below to the corresponding demo passwords shared privately by the project owner. Keep the configuration local. Select **Aura Events** and click the green **Run** button.

| Workspace | User ID | Password environment variable |
|---|---|---|
| Manager | 1234567890 | `AURA_MANAGER_PASSWORD` |
| Employee | 1234567891 | `AURA_EMPLOYEE_PASSWORD` |
| Organizer | 1234567892 | `AURA_ORGANIZER_PASSWORD` |
| Accountant | 1234567893 | `AURA_ACCOUNTANT_PASSWORD` |

With JDK 21 and the same environment variables set in your terminal, you can also run `./mvnw javafx:run` on macOS/Linux or `.\mvnw.cmd javafx:run` in Windows PowerShell.
