-- ============================================================
-- AquaMekong — V23: link chia sẻ chỉ đọc cho bản tin HTX
-- ============================================================
-- Một tài khoản (HTX là tài khoản thường, dùng lại station_watches của chính tài khoản đó) có tối đa một link đang
-- hoạt động. Chỉ lưu SHA-256 hex (64 ký tự) của token ngẫu nhiên; token gốc chỉ trả về một lần lúc tạo.
CREATE TABLE bulletin_shares (
    id               BIGSERIAL PRIMARY KEY,
    user_id          BIGINT       NOT NULL REFERENCES users(id) ON DELETE CASCADE,
    token_hash       VARCHAR(64)  NOT NULL UNIQUE CHECK (char_length(token_hash) = 64),
    title            VARCHAR(100),
    show_field_names BOOLEAN      NOT NULL DEFAULT FALSE,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    revoked_at       TIMESTAMPTZ
);

CREATE INDEX idx_bulletin_shares_user ON bulletin_shares (user_id);

-- Mỗi tài khoản chỉ giữ tối đa một link chia sẻ chưa thu hồi
CREATE UNIQUE INDEX uq_bulletin_shares_active_user ON bulletin_shares (user_id) WHERE revoked_at IS NULL;
