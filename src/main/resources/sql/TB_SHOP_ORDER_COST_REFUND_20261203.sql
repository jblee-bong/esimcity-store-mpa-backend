-- 자사몰 eSIM 환불 때 공급사에서 돌려받은 원가 (2026-12-03). 백엔드 배포 전에 실행
-- 순익 = 정산가 - (원가 - cost_refund_krw). 관리자 주문 목록 [원가 환급]에서 적음
ALTER TABLE TB_SHOP_ORDER ADD COLUMN IF NOT EXISTS cost_refund_krw INT NOT NULL DEFAULT 0 COMMENT '공급사에서 돌려받은 원가';

-- 장비 반품 입고 시각 (재고 + 대수, 원가 0). 관리자 주문 목록 [반품 입고]
ALTER TABLE TB_SHOP_ORDER ADD COLUMN IF NOT EXISTS restock_dt DATETIME NULL COMMENT '장비 반품 입고 시각';
