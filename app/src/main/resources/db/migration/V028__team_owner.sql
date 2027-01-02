-- Add optional team owner name and photo (using existing image table with kind='PHOTO').
ALTER TABLE team ADD COLUMN owner_name text NULL CHECK (owner_name IS NULL OR char_length(owner_name) BETWEEN 1 AND 80);
ALTER TABLE team ADD COLUMN owner_photo_image_id uuid NULL;
ALTER TABLE team ADD CONSTRAINT team_owner_photo_same_tournament_fk
    FOREIGN KEY (owner_photo_image_id, tournament_id) REFERENCES image (id, tournament_id);
