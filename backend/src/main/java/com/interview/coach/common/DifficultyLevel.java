package com.interview.coach.common;

public enum DifficultyLevel {
    EASY,
    MEDIUM,
    HARD;

    public String getValue() {
        return name();
    }

    public static DifficultyLevel fromString(String value) {
        if (value == null) return MEDIUM;
        try {
            return valueOf(value.toUpperCase());
        } catch (IllegalArgumentException e) {
            return MEDIUM;
        }
    }
}
