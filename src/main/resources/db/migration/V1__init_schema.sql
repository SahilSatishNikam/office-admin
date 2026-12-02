-- CodeMetric Production Schema (MySQL 8 & H2 MySQL-mode compatible)

CREATE TABLE IF NOT EXISTS users (
    id BIGINT NOT NULL AUTO_INCREMENT,
    avatar_initials VARCHAR(5),
    created_at DATETIME(6),
    email VARCHAR(255) NOT NULL,
    email_notifications_enabled BOOLEAN,
    enabled BOOLEAN NOT NULL,
    full_name VARCHAR(255) NOT NULL,
    password VARCHAR(255) NOT NULL,
    phone_number VARCHAR(255),
    reminder_minutes_before INT,
    reset_token VARCHAR(128),
    reset_token_expires_at DATETIME(6),
    role VARCHAR(255) NOT NULL,
    sms_notifications_enabled BOOLEAN,
    username VARCHAR(255) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_users_email UNIQUE (email),
    CONSTRAINT uk_users_username UNIQUE (username)
);

CREATE TABLE IF NOT EXISTS social_accounts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    access_token TEXT,
    badge_class VARCHAR(255),
    brand_color VARCHAR(255),
    connected BOOLEAN NOT NULL,
    engagement_rate DOUBLE,
    external_id VARCHAR(255),
    followers_count BIGINT,
    growth_rate DOUBLE,
    handle VARCHAR(255) NOT NULL,
    oauth_connected BOOLEAN,
    platform VARCHAR(255) NOT NULL,
    posts_count INT,
    profile_url VARCHAR(255),
    refresh_token TEXT,
    token_expires_at DATETIME(6),
    updated_at DATETIME(6),
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS social_posts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    account_handle VARCHAR(255),
    caption TEXT NOT NULL,
    comments_count BIGINT,
    confirmation_sent BOOLEAN,
    created_at DATETIME(6),
    engagement_rate DOUBLE,
    likes_count BIGINT,
    media_type VARCHAR(255),
    media_url LONGTEXT,
    platform VARCHAR(255) NOT NULL,
    platform_class VARCHAR(255) NOT NULL,
    published_at DATETIME(6),
    reach_count BIGINT,
    recipient_email VARCHAR(255),
    recipient_phone VARCHAR(255),
    remind_email BOOLEAN,
    remind_sms BOOLEAN,
    reminder_minutes_before INT,
    reminder_sent BOOLEAN,
    scheduled_at DATETIME(6),
    shares_count BIGINT,
    status VARCHAR(255) NOT NULL,
    title VARCHAR(255) NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS dashboard_folders (
    id BIGINT NOT NULL AUTO_INCREMENT,
    color VARCHAR(20),
    created_at DATETIME(6),
    description VARCHAR(255),
    icon VARCHAR(30),
    name VARCHAR(100) NOT NULL,
    updated_at DATETIME(6),
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS folder_records (
    id BIGINT NOT NULL AUTO_INCREMENT,
    folder_id BIGINT NOT NULL,
    item_type VARCHAR(50) NOT NULL,
    item_id BIGINT,
    title VARCHAR(200) NOT NULL,
    subtitle VARCHAR(255),
    content TEXT,
    media_url LONGTEXT,
    media_type VARCHAR(50),
    badge VARCHAR(50),
    badge_color VARCHAR(30),
    created_at DATETIME(6),
    PRIMARY KEY (id),
    CONSTRAINT fk_folder_records_folder FOREIGN KEY (folder_id) REFERENCES dashboard_folders (id) ON DELETE CASCADE
);

CREATE TABLE IF NOT EXISTS follower_history (
    id BIGINT NOT NULL AUTO_INCREMENT,
    current_followers BIGINT NOT NULL,
    label_text VARCHAR(255) NOT NULL,
    period_tag VARCHAR(255) NOT NULL,
    previous_followers BIGINT NOT NULL,
    recorded_date DATE NOT NULL,
    PRIMARY KEY (id)
);

CREATE TABLE IF NOT EXISTS notifications (
    id BIGINT NOT NULL AUTO_INCREMENT,
    created_at DATETIME(6),
    message VARCHAR(255) NOT NULL,
    title VARCHAR(255) NOT NULL,
    type VARCHAR(255) NOT NULL,
    unread BOOLEAN NOT NULL,
    PRIMARY KEY (id)
);
