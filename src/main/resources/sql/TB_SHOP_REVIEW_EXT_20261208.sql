-- 네이버 스마트스토어 리뷰 건수·평점 (판매자센터 리뷰관리 엑셀 → 관리자 자사몰 > 리뷰 관리 [엑셀 올리기]).
-- 리뷰 글·작성자는 저장 안 함: 네이버 안내상 작성자 동의 없이 자사몰 노출 불가 → 상품 화면엔 "네이버 리뷰 N건 ★평균"만.
-- 구글 구조화 데이터(별점)에도 넣지 않음. 1회 실행
CREATE TABLE IF NOT EXISTS TB_SHOP_REVIEW_EXT (
    id           BIGINT AUTO_INCREMENT PRIMARY KEY,
    source       VARCHAR(20)  NOT NULL DEFAULT 'NAVER',
    source_key   VARCHAR(100) NOT NULL COMMENT '리뷰글번호 (다시 올려도 한 번만)',
    product_code VARCHAR(100) NOT NULL COMMENT 'TB_CATALOG_PRODUCT.code',
    rating       TINYINT      NOT NULL COMMENT '1~5',
    review_dt    DATETIME     NOT NULL COMMENT '원본 작성일',
    visible_yn   CHAR(1)      NOT NULL DEFAULT 'Y' COMMENT '네이버 전시상태 정상 = Y',
    regist_dt    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_review_ext (source, source_key),
    KEY idx_review_ext_product (product_code, visible_yn)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT '외부 판매처 리뷰 (건수·평점만)';
