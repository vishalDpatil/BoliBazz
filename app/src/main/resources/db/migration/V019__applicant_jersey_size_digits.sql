ALTER TABLE applicant ALTER COLUMN jersey_size SET DEFAULT '38';

UPDATE applicant
SET jersey_size = CASE UPPER(TRIM(jersey_size))
    WHEN 'S' THEN '36'
    WHEN 'M' THEN '38'
    WHEN 'L' THEN '40'
    WHEN 'XL' THEN '42'
    WHEN 'XXL' THEN '44'
    ELSE jersey_size
END
WHERE jersey_size IS NOT NULL;
