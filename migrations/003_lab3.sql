BEGIN;

ALTER TABLE event ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE venue ADD COLUMN IF NOT EXISTS version BIGINT NOT NULL DEFAULT 0;
ALTER TABLE import_operation ADD COLUMN IF NOT EXISTS object_key VARCHAR(255);
CREATE UNIQUE INDEX IF NOT EXISTS import_operation_object_key ON import_operation(object_key)
    WHERE object_key IS NOT NULL;
CREATE INDEX IF NOT EXISTS import_operation_running ON import_operation(started_at, id)
    WHERE status = 'RUNNING' AND object_key IS NOT NULL;

COMMIT;
