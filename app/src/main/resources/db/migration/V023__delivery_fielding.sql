-- Historical stumpings have no recorded keeper. Leave those credits unknown.
ALTER TABLE delivery DROP CONSTRAINT delivery_dismissal_type_check;
ALTER TABLE delivery
    ADD COLUMN fielder_squad_member_id uuid,
    ADD CONSTRAINT delivery_fielder_fk FOREIGN KEY (fielder_squad_member_id, tournament_id)
        REFERENCES squad_member (id, tournament_id),
    ADD CONSTRAINT delivery_dismissal_type_check CHECK (
        dismissal_type IN ('BOWLED', 'BOX_OUT', 'RUN_OUT', 'STUMPED', 'STUMPED_WIDE', 'RETIRED_HURT', 'CAUGHT')),
    ADD CONSTRAINT delivery_fielder_check CHECK (
        CASE WHEN dismissal_type = 'CAUGHT' THEN fielder_squad_member_id IS NOT NULL
             WHEN dismissal_type IN ('STUMPED', 'STUMPED_WIDE') THEN fielder_squad_member_id IS DISTINCT FROM bowler_squad_member_id
                                                    OR fielder_squad_member_id IS NULL
             ELSE fielder_squad_member_id IS NULL END);
