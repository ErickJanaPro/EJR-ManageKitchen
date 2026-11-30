ALTER TABLE table_reservations ADD COLUMN IF NOT EXISTS table_code VARCHAR(16);
ALTER TABLE table_reservations ADD COLUMN IF NOT EXISTS table_zone VARCHAR(40);

CREATE INDEX IF NOT EXISTS idx_table_reservations_date_slot_table
    ON table_reservations (reservation_date, time_slot, table_code);