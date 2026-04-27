ALTER TABLE inventory_command_record
    ADD COLUMN IF NOT EXISTS reference_operation_id VARCHAR(64) DEFAULT NULL AFTER operation_id;

ALTER TABLE inventory_command_record
    ADD INDEX IF NOT EXISTS idx_inventory_command_reference_operation_id (reference_operation_id);
