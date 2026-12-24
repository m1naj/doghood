-- P1-2: family access (owner-managed household members and email invitations).

CREATE TABLE household_members (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    member_user_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    role varchar(20) NOT NULL,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL,
    CONSTRAINT household_members_role_allowed CHECK (role IN ('FAMILY_ADMIN', 'MEMBER')),
    CONSTRAINT household_members_not_self CHECK (owner_id <> member_user_id),
    CONSTRAINT household_members_unique UNIQUE (owner_id, member_user_id)
);

CREATE INDEX household_members_member_idx
    ON household_members (member_user_id, created_at);

CREATE TABLE household_invitations (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    invitee_email varchar(320) NOT NULL,
    role varchar(20) NOT NULL,
    token_hash varchar(64) NOT NULL UNIQUE,
    status varchar(16) NOT NULL,
    created_at timestamptz NOT NULL,
    expires_at timestamptz NOT NULL,
    responded_at timestamptz,
    CONSTRAINT household_invitations_role_allowed CHECK (role IN ('FAMILY_ADMIN', 'MEMBER')),
    CONSTRAINT household_invitations_status_allowed CHECK (status IN ('PENDING', 'ACCEPTED', 'DECLINED', 'REVOKED', 'EXPIRED')),
    CONSTRAINT household_invitations_email_lower CHECK (invitee_email = lower(invitee_email)),
    CONSTRAINT household_invitations_responded_state CHECK (
        (status = 'PENDING') = (responded_at IS NULL)
    )
);

CREATE INDEX household_invitations_owner_idx
    ON household_invitations (owner_id, created_at DESC);

CREATE UNIQUE INDEX household_invitations_pending_unique
    ON household_invitations (owner_id, invitee_email)
    WHERE status = 'PENDING';
