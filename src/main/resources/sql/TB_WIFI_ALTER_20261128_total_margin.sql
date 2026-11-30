-- 포켓와이파이 카테고리: 총량·월간 상품 전용 마진율 (2026-11-28)
-- 비어 있으면(NULL) 상위 지역 → 기본 마진율(margin_rate)을 그대로 사용 → 실행만 해서는 가격이 바뀌지 않음
ALTER TABLE TB_WIFI_CATEGORY
    ADD COLUMN IF NOT EXISTS total_margin_rate DOUBLE NULL COMMENT '총량·월간 마진율(%) NULL=기본 마진율' AFTER margin_rate;
