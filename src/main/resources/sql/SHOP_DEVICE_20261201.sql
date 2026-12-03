-- 자사몰 장비 판매 (CityFi T8 등). 상품은 TB_CATALOG_PRODUCT.product_type = 'DEVICE', 옵션 = 1대/2대/3대 묶음
-- 결제 → 재고 차감 + 포인트 지급 → 관리자가 송장 입력(발송 알림) → 배송 완료. 1회 실행 (다시 돌려도 됨)

ALTER TABLE TB_CATALOG_PRODUCT
    ADD COLUMN IF NOT EXISTS stock     INT NULL COMMENT '장비 재고(대). NULL = 재고 관리 안 함' AFTER category_id,
    ADD COLUMN IF NOT EXISTS unit_cost INT NULL COMMENT '장비 원가(원/대). 주문 목록 순익 계산용' AFTER stock;

ALTER TABLE TB_CHANNEL_LISTING
    ADD COLUMN IF NOT EXISTS summary       VARCHAR(500) NULL COMMENT '상품 한 줄 소개' AFTER image_url,
    ADD COLUMN IF NOT EXISTS detail_images TEXT         NULL COMMENT '상세 이미지 URL (한 줄에 하나)' AFTER summary;

ALTER TABLE TB_CATALOG_SKU
    ADD COLUMN IF NOT EXISTS unit_count INT NULL COMMENT '장비 묶음 대수 (1대/2대/3대)' AFTER max_days,
    ADD COLUMN IF NOT EXISTS earn_point INT NULL COMMENT '구매 시 지급 포인트 (결제 완료 때)' AFTER unit_count;

ALTER TABLE TB_CHANNEL_LISTING_SKU
    ADD COLUMN IF NOT EXISTS list_price INT NULL COMMENT '정가 (할인 전, 화면에 취소선)' AFTER price;

ALTER TABLE TB_SHOP_ORDER
    ADD COLUMN IF NOT EXISTS product_type VARCHAR(20)  NOT NULL DEFAULT 'ESIM' COMMENT 'ESIM / DEVICE' AFTER product_code,
    ADD COLUMN IF NOT EXISTS unit_count   INT          NULL COMMENT '장비 대수' AFTER product_type,
    ADD COLUMN IF NOT EXISTS ship_name    VARCHAR(50)  NULL AFTER tel,
    ADD COLUMN IF NOT EXISTS ship_tel     VARCHAR(20)  NULL AFTER ship_name,
    ADD COLUMN IF NOT EXISTS ship_zip     VARCHAR(10)  NULL AFTER ship_tel,
    ADD COLUMN IF NOT EXISTS ship_addr1   VARCHAR(200) NULL AFTER ship_zip,
    ADD COLUMN IF NOT EXISTS ship_addr2   VARCHAR(200) NULL AFTER ship_addr1,
    ADD COLUMN IF NOT EXISTS ship_memo    VARCHAR(200) NULL AFTER ship_addr2,
    ADD COLUMN IF NOT EXISTS ship_status  VARCHAR(20)  NULL COMMENT 'READY 발송 대기 / SHIPPED 발송 / DELIVERED 배송 완료 / CANCELED' AFTER ship_memo,
    ADD COLUMN IF NOT EXISTS courier      VARCHAR(30)  NULL AFTER ship_status,
    ADD COLUMN IF NOT EXISTS tracking_no  VARCHAR(50)  NULL AFTER courier,
    ADD COLUMN IF NOT EXISTS shipped_dt   DATETIME     NULL AFTER tracking_no;
