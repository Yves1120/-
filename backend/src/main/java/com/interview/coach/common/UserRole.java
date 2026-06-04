package com.interview.coach.common;

public enum UserRole {
    USER,
    ADMIN;

    public String getValue() {
        return name();
    }

    public String getAuthority() {
        return "ROLE_" + name();
    }

    public static UserRole fromString(String value) {
        if (value == null) return USER;
        try {
            return valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return USER;
        }
    }
}
