package com.lighthouse.learning.assignment;

public enum AssignmentType {
    MANDATORY,
    RECOMMENDED,
    VOLUNTARY;

    AssignmentState initialState() {
        return this == VOLUNTARY ? AssignmentState.ACCEPTED : AssignmentState.ASSIGNED;
    }
}
