-- 자사몰 리뷰: 산 회원만 (eSIM 발급 완료 / 장비 배송 완료 후), 주문 1건당 1개, 사진 최대 5장, 답글은 관리자만.
-- 리뷰 포인트 = 실제 결제 금액 × 비율(글 / 사진). 기본값은 TB_CODE(SHOP), 상품마다 덮어쓰기. 1회 실행 (다시 돌려도 됨)

CREATE TABLE IF NOT EXISTS TB_SHOP_REVIEW (
    id            BIGINT AUTO_INCREMENT PRIMARY KEY,
    shop_order_id BIGINT        NOT NULL COMMENT 'TB_SHOP_ORDER.id',
    member_id     BIGINT        NOT NULL,
    product_code  VARCHAR(100)  NOT NULL,
    rating        TINYINT       NOT NULL COMMENT '1~5',
    content       VARCHAR(2000) NOT NULL,
    images        TEXT          NULL COMMENT '사진 URL (한 줄에 하나, 최대 5)',
    point         INT           NOT NULL DEFAULT 0 COMMENT '지금 지급돼 있는 리뷰 포인트',
    visible_yn    CHAR(1)       NOT NULL DEFAULT 'Y',
    hidden_memo   VARCHAR(300)  NULL COMMENT '숨김 사유',
    reply         VARCHAR(2000) NULL COMMENT '관리자 답글',
    reply_dt      DATETIME      NULL,
    regist_dt     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    modify_dt     DATETIME      NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    UNIQUE KEY uk_shop_review_order (shop_order_id),
    KEY idx_shop_review_product (product_code, visible_yn, id)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT '자사몰 리뷰';

-- 상품별 리뷰 포인트 (NULL = 기본값 사용, 비율 0 = 지급 안 함)
ALTER TABLE TB_CATALOG_PRODUCT
    ADD COLUMN IF NOT EXISTS review_text_rate  DECIMAL(5,2) NULL COMMENT '글 리뷰 포인트 %' AFTER unit_cost,
    ADD COLUMN IF NOT EXISTS review_photo_rate DECIMAL(5,2) NULL COMMENT '사진 리뷰 포인트 %' AFTER review_text_rate,
    ADD COLUMN IF NOT EXISTS review_min_point  INT          NULL COMMENT '최소 지급 P' AFTER review_photo_rate,
    ADD COLUMN IF NOT EXISTS review_max_point  INT          NULL COMMENT '최대 지급 P (0 = 한도 없음)' AFTER review_min_point;

-- 기본값 (코드관리 SHOP 그룹. 관리자 자사몰 → 리뷰 관리에서 바꿈)
INSERT INTO TB_CODE (code_cd, code_group, code_prefix, code_name, code_sub_name, code_order, regist_dt, modify_dt, del_yn, use_yn, code_value)
SELECT v.cd, 'SHOP', '', v.nm, '', v.ord, NOW(), NOW(), 'N', 'Y', v.val
FROM (SELECT '00' AS cd, '자사몰' AS nm, 0 AS ord, '' AS val
      UNION ALL SELECT 'RVTXT', '리뷰 포인트 글 %', 1, '1'
      UNION ALL SELECT 'RVPHO', '리뷰 포인트 사진 %', 2, '3'
      UNION ALL SELECT 'RVMIN', '리뷰 포인트 최소 P', 3, '100'
      UNION ALL SELECT 'RVMAX', '리뷰 포인트 최대 P', 4, '5000') v
WHERE NOT EXISTS (SELECT 1 FROM TB_CODE c WHERE c.code_group = 'SHOP' AND c.code_cd = v.cd);
