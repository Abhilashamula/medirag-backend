-- pgvector must be installed by the database administrator.
DO $$
BEGIN
    IF to_regclass('public.documents') IS NOT NULL THEN
        ALTER TABLE documents ADD COLUMN IF NOT EXISTS file_hash varchar(64);
        ALTER TABLE documents ADD COLUMN IF NOT EXISTS progress_percent integer NOT NULL DEFAULT 0;
        ALTER TABLE documents ADD COLUMN IF NOT EXISTS processing_error text;
        ALTER TABLE documents ADD COLUMN IF NOT EXISTS processed_at timestamp;

        CREATE INDEX IF NOT EXISTS idx_documents_file_hash ON documents(file_hash);
        CREATE INDEX IF NOT EXISTS idx_documents_processing_status ON documents(processing_status);
    END IF;
END $$;
