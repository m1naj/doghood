package com.doghood.household.domain;

/**
 * Access roles for a dog's household. OWNER is the dog owner (implicit);
 * FAMILY_ADMIN helps care for pets; MEMBER is read-only plus reminder completion.
 */
public enum HouseholdRole {
    OWNER,
    FAMILY_ADMIN,
    MEMBER;

    public boolean canEditDog() {
        return this == OWNER || this == FAMILY_ADMIN;
    }

    public boolean canManageAccess() {
        return this == OWNER;
    }

    public boolean isAssignable() {
        return this == FAMILY_ADMIN || this == MEMBER;
    }
}
