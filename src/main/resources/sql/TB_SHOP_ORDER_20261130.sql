-- 자사몰 주문 (회원·포인트는 CityFi 와 같이: TB_WIFI_MEMBER / point_balance)
-- 결제 흐름: PAY_READY → (PayUp 승인) PAID → 발급 issue_status READY → DONE / FAILED
CREATE TABLE IF NOT EXISTS TB_SHOP_ORDER (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_no         VARCHAR(30)  NOT NULL COMMENT 'SH + 시각 + 난수 (PayUp orderNumber)',
    member_id        BIGINT       NOT NULL COMMENT 'TB_WIFI_MEMBER.id',
    listing_sku_id   BIGINT       NOT NULL COMMENT '자사몰 옵션 (TB_CHANNEL_LISTING_SKU.id)',
    sku_id           BIGINT       NOT NULL COMMENT '상품 마스터 SKU',
    product_code     VARCHAR(100) NOT NULL COMMENT '판매자상품코드',
    product_name     VARCHAR(300) NOT NULL COMMENT '주문 당시 상품명 + 옵션 + 일수',
    esim_type        VARCHAR(10)  NULL COMMENT '발급 공급사 코드 (MatchInfo 와 같음)',
    esim_product_id  VARCHAR(200) NULL COMMENT '발급 공급사 상품ID',
    days             INT          NULL COMMENT '발급 일수 (ESIMACCESS 데일리 periodNum)',
    total_krw        INT          NOT NULL COMMENT '상품 금액 (서버 계산)',
    point_used       INT          NOT NULL DEFAULT 0,
    pay_krw          INT          NOT NULL COMMENT '실제 결제 금액',
    earn_point       INT          NOT NULL DEFAULT 0,
    email            VARCHAR(200) NOT NULL COMMENT 'QR 받을 메일',
    tel              VARCHAR(20)  NOT NULL COMMENT 'QR 받을 휴대폰',
    payment_status   VARCHAR(20)  NOT NULL COMMENT 'PAY_READY / POINT_ONLY / PAID / PAY_FAILED / REFUNDED / REFUND_FAILED',
    pg_transaction_id VARCHAR(100) NULL,
    issue_status     VARCHAR(20)  NOT NULL DEFAULT 'READY' COMMENT 'READY / DONE / FAILED',
    issue_error      VARCHAR(500) NULL,
    regist_dt        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    paid_dt          DATETIME     NULL,
    UNIQUE KEY uk_shop_order_no (order_no),
    KEY idx_shop_order_member (member_id, regist_dt)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT '자사몰 주문';
