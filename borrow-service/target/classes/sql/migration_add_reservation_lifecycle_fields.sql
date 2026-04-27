ALTER TABLE book_reservation
    ADD COLUMN IF NOT EXISTS copy_id BIGINT NULL COMMENT 'Ready reservation reserved copy id' AFTER book_id,
    ADD COLUMN IF NOT EXISTS ready_date DATETIME NULL COMMENT 'Reservation ready time' AFTER reservation_date,
    ADD COLUMN IF NOT EXISTS expiry_date DATETIME NULL COMMENT 'Reservation expiry time' AFTER ready_date,
    ADD COLUMN IF NOT EXISTS cancel_date DATETIME NULL COMMENT 'Reservation cancel time' AFTER expiry_date,
    ADD COLUMN IF NOT EXISTS complete_date DATETIME NULL COMMENT 'Reservation complete time' AFTER cancel_date;

CREATE INDEX idx_book_reservation_book_status_date
    ON book_reservation (book_id, status, reservation_date);

CREATE INDEX idx_book_reservation_status_expiry
    ON book_reservation (status, expiry_date);

CREATE INDEX idx_book_reservation_user_book_status
    ON book_reservation (user_id, book_id, status);
