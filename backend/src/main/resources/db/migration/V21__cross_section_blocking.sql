-- P2-2: allow user-level blocks to target lost pets, place reviews and public dog cards.

ALTER TABLE user_blocks
    DROP CONSTRAINT user_blocks_target_type_allowed;

ALTER TABLE user_blocks
    ADD CONSTRAINT user_blocks_target_type_allowed CHECK (
        target_type IN ('COMMUNITY_POST', 'LOST_PET_REPORT', 'PLACE_REVIEW', 'PUBLIC_DOG_CARD')
    );
