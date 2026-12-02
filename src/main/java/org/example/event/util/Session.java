package org.example.event.util;

import org.example.event.model.User;

public final class Session {
    private User user;

    public User user() {
        return user;
    }

    void signIn(User user) {
        this.user = user;
    }

    void clear() {
        user = null;
    }
}
