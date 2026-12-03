-- 자사몰 할인율 (2026-12-03): 공급사별. 자사몰 자동 가격 = 스마트스토어 규칙 가격 × (1 - 할인율/100), 100원 단위
-- 스마트스토어 가격 계산은 이 칸을 쓰지 않음. 기본 0 → 실행만 해서는 가격이 바뀌지 않음. 고정 가격 옵션은 할인 안 함
ALTER TABLE TB_ESIM_PRICE
    ADD COLUMN IF NOT EXISTS shop_discount DECIMAL(5,2) NOT NULL DEFAULT 0 COMMENT '자사몰 할인율(%), 자사몰 자동 가격에만 적용';
