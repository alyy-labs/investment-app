CREATE DATABASE IF NOT EXISTS investapp;
USE investapp;

CREATE TABLE IF NOT EXISTS users (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    username      VARCHAR(50) COLLATE utf8mb4_bin NOT NULL UNIQUE,
    full_name     VARCHAR(100),
    password_hash VARCHAR(255) NOT NULL,
    password_salt VARCHAR(64)  NOT NULL,
    balance       DECIMAL(15,2) NOT NULL DEFAULT 0,
    created_at    DATETIME DEFAULT CURRENT_TIMESTAMP
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS transactions (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT NOT NULL,
    symbol        VARCHAR(20),
    asset_name    VARCHAR(60),
    category      ENUM('STOCK','ETF','COMMODITY','CRYPTO'),
    side          ENUM('BUY','SELL'),
    quantity      DECIMAL(20,8),
    unit_price    DECIMAL(20,8),
    total         DECIMAL(15,2),
    balance_after DECIMAL(15,2),
    created_at    DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_transactions_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_transactions_user_created (user_id, created_at)
) ENGINE=InnoDB;

CREATE TABLE IF NOT EXISTS fund_transfers (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id       BIGINT NOT NULL,
    type          ENUM('DEPOSIT','WITHDRAWAL'),
    amount        DECIMAL(15,2),
    balance_after DECIMAL(15,2),
    created_at    DATETIME DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_fund_transfers_user FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE,
    INDEX idx_fund_transfers_user_created (user_id, created_at)
) ENGINE=InnoDB;
