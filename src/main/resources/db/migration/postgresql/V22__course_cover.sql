ALTER TABLE course
    ADD COLUMN cover_key text,
    ADD COLUMN cover_content_type text;

ALTER TABLE course
    ADD CONSTRAINT course_cover_check CHECK (
        (cover_key IS NULL) = (cover_content_type IS NULL)
        AND (cover_key IS NULL OR length(cover_key) BETWEEN 1 AND 200)
        AND (cover_content_type IS NULL OR cover_content_type IN ('image/png', 'image/jpeg', 'image/webp'))
    );
