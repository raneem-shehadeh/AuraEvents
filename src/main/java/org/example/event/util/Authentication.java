package org.example.event.util;

import org.example.event.model.Employee;
import org.example.event.model.Role;
import org.example.event.model.User;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

final class Authentication {
    private static final String DEMO_MANAGER_ID = "1234567890";

    private Authentication() {}

    static User authenticate(String id, String password, ApplicationData data) {
        int key;
        try {
            key = Integer.parseInt(id);
            if (key <= 0) return null;
        } catch (NumberFormatException invalidId) {
            return null;
        }
        String configuredManagerId = System.getenv("AURA_MANAGER_ID");
        boolean managerAlias = id.equals(configuredManagerId);
        int lookupId = managerAlias ? Integer.parseInt(DEMO_MANAGER_ID) : key;
        Employee account = data.staff(lookupId);
        if (account == null || !account.isActive()) return null;
        boolean valid = account.passwordHash() != null && PasswordHashes.verify(password, account.passwordHash());
        if (!valid && lookupId == Integer.parseInt(DEMO_MANAGER_ID) && account.accountRole() == Role.MANAGER
                && (configuredManagerId == null || managerAlias)) {
            valid = configuredPasswordMatches("AURA_MANAGER_PASSWORD", password);
        }
        if (!valid && id.equals(EmployeeSampleData.DEMO_EMPLOYEE_ID) && account.accountRole() == Role.EMPLOYEE) {
            valid = configuredPasswordMatches("AURA_EMPLOYEE_PASSWORD", password);
        }
        if (!valid && id.equals(ApplicationData.DEMO_ORGANIZER_ID) && account.accountRole() == Role.ORGANIZER) {
            valid = configuredPasswordMatches("AURA_ORGANIZER_PASSWORD", password);
        }
        if (!valid && key == ApplicationData.DEMO_ACCOUNTANT_ID && account.accountRole() == Role.ACCOUNTANT) {
            valid = configuredPasswordMatches("AURA_ACCOUNTANT_PASSWORD", password);
        }
        return valid ? new User(id, account.fullName(), account.accountRole(), account.key()) : null;
    }

    private static boolean configuredPasswordMatches(String variable, String entered) {
        String expected = System.getenv(variable);
        return expected != null && !expected.isBlank() && passwordsMatch(expected, entered);
    }

    private static boolean passwordsMatch(String expected, String entered) {
        return MessageDigest.isEqual(expected.getBytes(StandardCharsets.UTF_8), entered.getBytes(StandardCharsets.UTF_8));
    }
}
