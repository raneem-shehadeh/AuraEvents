package org.example.event.util;

import org.example.event.dao.UserDAO;
import org.example.event.model.Employee;

import java.sql.SQLException;

final class Authentication {
    private Authentication() {}

    static Employee authenticate(String id, String password, UserDAO users) throws SQLException {
        if (id == null || !id.matches("[0-9]{1,10}") || password == null || password.isBlank()) return null;
        int key;
        try {
            key = Integer.parseInt(id);
        } catch (NumberFormatException invalidId) {
            return null;
        }
        return key > 0 ? users.authenticate(key, password) : null;
    }
}
