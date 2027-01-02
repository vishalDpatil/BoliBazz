-- Optional organizer override for Man of the Match (C-79).
-- When NULL on an Official match, the app uses the auto-calculated top MVP scorer (P-19).
ALTER TABLE match
    ADD COLUMN man_of_the_match_squad_member_id UUID REFERENCES squad_member(id);
