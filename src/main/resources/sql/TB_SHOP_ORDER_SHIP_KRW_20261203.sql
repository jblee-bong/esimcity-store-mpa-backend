-- 자사몰 장비 배송비 (2026-12-03). 백엔드 배포 전에 실행
-- 1. 상품마다 배송비 (관리자 자사몰 → 장비 판매관리에서 수정). eSIM 은 0
ALTER TABLE TB_CATALOG_PRODUCT ADD COLUMN IF NOT EXISTS ship_krw INT NOT NULL DEFAULT 0 COMMENT '배송비 (장비, 편도)';
UPDATE TB_CATALOG_PRODUCT SET ship_krw = 4000 WHERE product_type = 'DEVICE' AND ship_krw = 0;
SELECT code, product_type, ship_krw FROM TB_CATALOG_PRODUCT WHERE product_type = 'DEVICE';

-- 2. 주문에 낸 배송비 기록. total_krw = 상품 + 배송비. eSIM·지난 주문은 0
ALTER TABLE TB_SHOP_ORDER ADD COLUMN IF NOT EXISTS ship_krw INT NOT NULL DEFAULT 0 COMMENT '배송비' AFTER total_krw;
