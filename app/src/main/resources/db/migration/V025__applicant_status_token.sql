-- Private per-applicant receipt token for returning payment-status lookups.
-- Never exposed to public viewer endpoints or organizer list responses.
ALTER TABLE applicant ADD COLUMN status_token uuid UNIQUE;
