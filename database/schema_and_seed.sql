-- ============================================================================
-- Campus Print Centre (24RP01094) - MySQL Schema & Seed Export
-- Compatible with AwardSpace / phpMyAdmin MySQL 5.7+ / 8.0+ / MariaDB 10.4+
-- Note: Select your target database in phpMyAdmin before importing this file.
-- ============================================================================

SET SQL_MODE = "NO_AUTO_VALUE_ON_ZERO";
START TRANSACTION;
SET time_zone = "+00:00";

-- Drop child table first if re-importing into an existing schema
DROP TABLE IF EXISTS `print_requests`;
DROP TABLE IF EXISTS `users`;

-- ----------------------------------------------------------------------------
-- Table: users
-- Stores preconfigured and operator-registered accounts with role & bcrypt hash
-- ----------------------------------------------------------------------------
CREATE TABLE `users` (
  `user_id` INT NOT NULL AUTO_INCREMENT,
  `full_name` VARCHAR(100) NOT NULL,
  `username` VARCHAR(50) NOT NULL,
  `password_hash` VARCHAR(255) NOT NULL,
  `role` ENUM('staff_requester', 'print_operator') NOT NULL,
  PRIMARY KEY (`user_id`),
  UNIQUE KEY `uk_users_username` (`username`)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- Table: print_requests
-- Stores print job metadata, uploaded PDF relative path, lifecycle status,
-- and soft-delete timestamp (deleted_at). Hard/cascading deletes prohibited.
-- ----------------------------------------------------------------------------
CREATE TABLE `print_requests` (
  `request_id` INT NOT NULL AUTO_INCREMENT,
  `requester_id` INT NOT NULL,
  `document_title` VARCHAR(255) NOT NULL,
  `page_count` INT NOT NULL,
  `copies` INT NOT NULL,
  `print_mode` ENUM('black_and_white', 'colour') NOT NULL,
  `file_path` VARCHAR(255) NOT NULL,
  `status` ENUM('pending', 'in_progress', 'ready') NOT NULL DEFAULT 'pending',
  `created_at` DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  `deleted_at` DATETIME NULL DEFAULT NULL,
  PRIMARY KEY (`request_id`),
  KEY `idx_print_requests_requester` (`requester_id`),
  KEY `idx_print_requests_active_status` (`deleted_at`, `status`, `created_at`),
  CONSTRAINT `fk_print_requests_requester`
    FOREIGN KEY (`requester_id`)
    REFERENCES `users` (`user_id`)
    ON DELETE RESTRICT
    ON UPDATE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- ----------------------------------------------------------------------------
-- Seed Data: Exactly two preconfigured accounts (one per role)
--   1) Staff Requester: requester1 / Req2026Pass
--   2) Print Operator : operator1  / Op2026Pass
-- ----------------------------------------------------------------------------
INSERT INTO `users` (`user_id`, `full_name`, `username`, `password_hash`, `role`) VALUES
(1, 'Alice Uwimana', 'requester1', '$2y$10$QsQHfo4.Nyd2wcs.4Yo2ueJbiu3wZ9mLzMYdvqQwg7L7oqfQjY/iy', 'staff_requester'),
(2, 'Jean Bosco Mugisha', 'operator1', '$2y$10$kLslNwqQ/kiGs4u46v4qQOZ2IW5Mw35tiTygKtpxizINcgoAAR0M6', 'print_operator');

COMMIT;
