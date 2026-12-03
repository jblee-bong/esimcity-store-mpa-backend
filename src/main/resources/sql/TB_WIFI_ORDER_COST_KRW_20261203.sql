-- 포켓와이파이 충전 주문: 주문 시점 환율·원가(원) 저장 (2026-12-03)
-- 기존 주문은 NULL → 관리자 목록에서 현재 환율(코드관리 WIFI RATE)로 계산해서 보여 줌
ALTER TABLE TB_WIFI_ORDER
    ADD COLUMN IF NOT EXISTS usd_rate DECIMAL(10,2) NULL COMMENT '주문 시점 환율(원/$, 코드관리 WIFI RATE)' AFTER settlement_usd,
    ADD COLUMN IF NOT EXISTS cost_krw INT NULL COMMENT '주문 시점 원가(원) = settlement_usd × usd_rate' AFTER usd_rate;

-- (선택) 지금까지 주문도 현재 환율로 고정하려면:
-- UPDATE TB_WIFI_ORDER o
--    JOIN TB_CODE c ON c.code_group = 'WIFI' AND c.code_cd = 'RATE'
--    SET o.usd_rate = c.code_value, o.cost_krw = ROUND(o.settlement_usd * c.code_value)
--  WHERE o.cost_krw IS NULL AND o.settlement_usd IS NOT NULL;
