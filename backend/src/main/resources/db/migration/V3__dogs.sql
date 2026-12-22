CREATE TABLE dogs (
    id uuid PRIMARY KEY,
    owner_id uuid NOT NULL REFERENCES app_users(id) ON DELETE CASCADE,
    name varchar(80) NOT NULL,
    breed varchar(120),
    birth_date date,
    sex varchar(16),
    notes varchar(1000),
    public_profile boolean NOT NULL DEFAULT false,
    created_at timestamptz NOT NULL,
    updated_at timestamptz NOT NULL
);

CREATE INDEX dogs_owner_created_idx ON dogs (owner_id, created_at DESC, name ASC);
