package com.interview.coach.common;

public enum SessionStatus {
    IN_PROGRESS,
    COMPLETED;

    public String getValue() {
        return name();
    }
}
