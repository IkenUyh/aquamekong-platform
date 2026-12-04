-- ============================================================
-- AquaMekong — V23: API cho doanh nghiệp và dự án (Partner API keys, usage, webhooks)
-- ============================================================

-- Khoá API chỉ đọc cho đối tác/doanh nghiệp. Chỉ lưu tiền tố (amk_ + 12 hex) để tra cứu nhanh
-- và bản băm SHA-256 hex (64 ký tự); khoá thô chỉ hiển thị một lần lúc Admin cấp.
CREATE TABLE partner_api_keys (
    id                    BIGSERIAL PRIMARY KEY,
    name                  VARCHAR(120) NOT NULL,
    contact_email         VARCHAR(255),
    plan                  VARCHAR(20)  NOT NULL DEFAULT 'FREE' CHECK (plan IN ('FREE', 'PRO', 'ENTERPRISE')),
    key_prefix            VARCHAR(24)  NOT NULL UNIQUE,
    key_hash              VARCHAR(64)  NOT NULL,
    rate_limit_per_minute INTEGER      NOT NULL CHECK (rate_limit_per_minute > 0),
    daily_quota           INTEGER      NOT NULL CHECK (daily_quota > 0),
    active                BOOLEAN      NOT NULL DEFAULT TRUE,
    revoked_at            TIMESTAMPTZ,
    last_used_at          TIMESTAMPTZ,
    notes                 TEXT,
    created_by            VARCHAR(100),
    created_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    updated_at            TIMESTAMPTZ  NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_partner_api_keys_active ON partner_api_keys (active);

-- Thống kê lượt dùng theo ngày (giờ VN Asia/Ho_Chi_Minh), ghi gộp định kỳ từ bộ nhớ.
CREATE TABLE partner_api_usage_daily (
    id                 BIGSERIAL PRIMARY KEY,
    api_key_id         BIGINT      NOT NULL REFERENCES partner_api_keys(id) ON DELETE CASCADE,
    usage_date         DATE        NOT NULL,
    request_count      BIGINT      NOT NULL DEFAULT 0 CHECK (request_count >= 0),
    rate_limited_count BIGINT      NOT NULL DEFAULT 0 CHECK (rate_limited_count >= 0),
    updated_at         TIMESTAMPTZ NOT NULL DEFAULT NOW(),
    UNIQUE (api_key_id, usage_date)
);

CREATE INDEX idx_partner_api_usage_date ON partner_api_usage_daily (usage_date);

-- Webhook đăng ký theo khoá (trạm, ngưỡng, URL HTTPS). Chạy trong cùng lượt StationWatchJob,
-- chỉ gửi POST khi trạng thái vượt ngưỡng đổi; payload ký HMAC-SHA256 bằng secret riêng.
CREATE TABLE partner_webhooks (
    id                 BIGSERIAL PRIMARY KEY,
    api_key_id         BIGINT           NOT NULL REFERENCES partner_api_keys(id) ON DELETE CASCADE,
    station_id         BIGINT           NOT NULL REFERENCES stations(id) ON DELETE CASCADE,
    url                VARCHAR(500)     NOT NULL,
    secret             VARCHAR(128)     NOT NULL,
    threshold          DOUBLE PRECISION NOT NULL CHECK (threshold > 0 AND threshold <= 40),
    min_threshold      DOUBLE PRECISION CHECK (min_threshold IS NULL OR (min_threshold >= 0 AND min_threshold < threshold)),
    active             BOOLEAN          NOT NULL DEFAULT TRUE,
    forecast_exceeding BOOLEAN          NOT NULL DEFAULT FALSE,
    risk_until         DATE,
    last_delivered_at  TIMESTAMPTZ,
    last_status_code   INTEGER,
    last_error         TEXT,
    created_at         TIMESTAMPTZ      NOT NULL DEFAULT NOW(),
    updated_at         TIMESTAMPTZ      NOT NULL DEFAULT NOW()
);

CREATE INDEX idx_partner_webhooks_key     ON partner_webhooks (api_key_id);
CREATE INDEX idx_partner_webhooks_station ON partner_webhooks (station_id);

