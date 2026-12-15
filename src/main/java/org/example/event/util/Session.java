package org.example.event.util;

import org.example.event.model.Employee;

import org.example.event.model.User;

public final class Session {
    private User user;
    private Employee profile;

    public User user() {
        return user;
    }

    void signIn(Employee profile) {
        this.profile = profile;
        user = new User(profile.id(), profile.fullName(), profile.accountRole(), profile.key());
    }

    Employee profile() {
        return profile;
    }

    void clear() {
        user = null;
        profile = null;
    }
}
