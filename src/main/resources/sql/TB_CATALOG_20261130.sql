-- 상품 마스터 + 판매처(채널) 구조. 판매처가 늘어도 상품은 한 곳에서 관리
--   TB_CATALOG_PRODUCT  상품 (판매자상품코드 단위, eSIM/장비 구분 없이)
--   TB_CATALOG_SKU      판매 단위 (옵션명 조합) + 발급 연결 (MatchInfo 의 esim_type / esim_product_id)
--   TB_CHANNEL          판매처: TB_STORE 하나당 1개 (스마트스토어·쿠팡…) + 자사몰(SHOP)
--   TB_CHANNEL_LISTING      판매처 × 상품 (그 판매처의 상품번호·이름·상태·노출)
--   TB_CHANNEL_LISTING_SKU  판매처 × SKU (그 판매처의 옵션번호·가격·사용 여부)
-- 지금은 자사몰만 이 구조를 씀. 스마트스토어 주문 처리는 그대로 TB_MATCH_INFO (4단계 전까지)

CREATE TABLE IF NOT EXISTS TB_CATALOG_PRODUCT (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_type  VARCHAR(20)  NOT NULL DEFAULT 'ESIM' COMMENT 'ESIM / DEVICE',
    code          VARCHAR(100) NOT NULL COMMENT '판매자상품코드 (TB_ESIM_SPEC.seller_code 와 같음)',
    name          VARCHAR(300) NULL,
    use_yn        CHAR(1)      NOT NULL DEFAULT 'Y',
    regist_dt     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_dt     DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_catalog_product_code (code)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT '상품 마스터';

CREATE TABLE IF NOT EXISTS TB_CATALOG_SKU (
    id               BIGINT AUTO_INCREMENT PRIMARY KEY,
    product_id       BIGINT       NOT NULL,
    option_key       VARCHAR(500) NOT NULL COMMENT '옵션명1~4 를 | 로 이은 값 (같은 상품 안에서 SKU 구분)',
    option_name1     VARCHAR(200) NULL,
    option_name2     VARCHAR(200) NULL,
    option_name3     VARCHAR(200) NULL,
    option_name4     VARCHAR(200) NULL,
    esim_type        VARCHAR(10)  NULL COMMENT 'MatchInfo 와 같은 코드: 01 tel25 / 03 TSIM / 05 TUGE / 06 WORLDMOVE / 07 ESIMACCESS / 99 BULK',
    esim_product_id  VARCHAR(200) NULL COMMENT '공급사 상품ID (TB_API_PURCHASE_ITEM.api_purchase_item_procut_id)',
    esim_product_days VARCHAR(10) NULL COMMENT '데일리 일수 (MatchInfo esim_product_days, ESIMACCESS 발급 시 periodNum)',
    min_days         INT NULL COMMENT '일수 선택 옵션: 최소 일수 (ESIMACCESS 데일리)',
    max_days         INT NULL COMMENT '일수 선택 옵션: 최대 일수',
    use_yn           CHAR(1)      NOT NULL DEFAULT 'Y',
    regist_dt        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_dt        DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_catalog_sku (product_id, option_key),
    KEY idx_catalog_sku_esim (esim_type, esim_product_id)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT '판매 단위 + 발급 연결';

CREATE TABLE IF NOT EXISTS TB_CHANNEL (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    code         VARCHAR(50)  NOT NULL COMMENT 'SHOP = 자사몰, STORE_{TB_STORE.id} = 외부 판매처',
    name         VARCHAR(100) NULL,
    platform     VARCHAR(20)  NOT NULL COMMENT 'shop / naver / coupang / …',
    store_id     BIGINT       NULL COMMENT 'TB_STORE.id (자사몰은 NULL)',
    margin_rate  DOUBLE       NULL COMMENT '기본 마진율(%) — 원가 기준 가격 계산용 (나중)',
    fee_rate     DOUBLE       NULL COMMENT '판매처 수수료율(%) — 원가 기준 가격 계산용 (나중)',
    use_yn       CHAR(1)      NOT NULL DEFAULT 'Y',
    regist_dt    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_channel_code (code)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT '판매처';

CREATE TABLE IF NOT EXISTS TB_CHANNEL_LISTING (
    id                   BIGINT AUTO_INCREMENT PRIMARY KEY,
    channel_id           BIGINT       NOT NULL,
    product_id           BIGINT       NOT NULL,
    external_product_no  BIGINT       NULL COMMENT '판매처 상품번호 (TB_PRODUCT.origin_product_no)',
    name                 VARCHAR(300) NULL COMMENT '그 판매처에 보이는 상품명',
    image_url            VARCHAR(1000) NULL,
    status_type          VARCHAR(30)  NULL COMMENT '판매처 상태 (SALE / SUSPENSION / …)',
    visible_yn           CHAR(1)      NOT NULL DEFAULT 'Y' COMMENT '우리가 정하는 노출 여부 (자사몰은 처음 N)',
    margin_rate          DOUBLE       NULL COMMENT '상품별 마진 덮어쓰기 (나중)',
    regist_dt            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_dt            DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_listing (channel_id, product_id, external_product_no),
    KEY idx_listing_product (product_id)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT '판매처 × 상품';

CREATE TABLE IF NOT EXISTS TB_CHANNEL_LISTING_SKU (
    id                  BIGINT AUTO_INCREMENT PRIMARY KEY,
    listing_id          BIGINT  NOT NULL,
    sku_id              BIGINT  NOT NULL,
    external_option_id  BIGINT  NULL COMMENT '판매처 옵션번호 (TB_PRODUCT_OPTION.option_id)',
    price               INT     NULL COMMENT '판매가(원). 처음엔 스마트스토어 가격 그대로',
    usable              TINYINT(1) NOT NULL DEFAULT 1,
    regist_dt           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_dt           DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_listing_sku (listing_id, sku_id, external_option_id),
    KEY idx_listing_sku_sku (sku_id)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT '판매처 × SKU';
