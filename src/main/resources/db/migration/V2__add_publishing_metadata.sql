-- Track external platform post IDs, permalinks, and publishing failure reasons

ALTER TABLE social_posts ADD COLUMN external_post_id VARCHAR(255);
ALTER TABLE social_posts ADD COLUMN external_post_url VARCHAR(500);
ALTER TABLE social_posts ADD COLUMN publish_error TEXT;
