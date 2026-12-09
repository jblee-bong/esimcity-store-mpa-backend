-- 자사몰 eSIM 상품 스펙 (국가별 상세페이지 표). seller_code = 스마트스토어 판매자상품코드 (예: 'EA 그리스')
-- 데이터: TB_ESIM_SPEC_DATA_20261130.sql (scripts/spec_import.py 로 국가별로고정리 HTML 에서 생성)
CREATE TABLE IF NOT EXISTS TB_ESIM_SPEC (
    seller_code   VARCHAR(100) NOT NULL COMMENT '판매자상품코드',
    plan_type     VARCHAR(10)  NOT NULL COMMENT 'DAILY / UNLIMITED / TOTAL',
    title         VARCHAR(1000) NULL COMMENT '표시 이름 (다국가는 나라 목록)',
    carrier       TEXT         NULL COMMENT '통신사 (다국가는 나라별 통신사 목록)',
    network       VARCHAR(50)  NULL COMMENT '네트워크',
    day_count     VARCHAR(100) NULL COMMENT '사용 일수 차감',
    data_reset    VARCHAR(100) NULL COMMENT '데이터 리셋 (데일리만)',
    topup         VARCHAR(50)  NULL COMMENT '충전',
    after_quota   VARCHAR(100) NULL COMMENT '데이터 소진 시',
    install_where VARCHAR(50)  NULL COMMENT '한국/현지 등록',
    valid_period  VARCHAR(100) NULL COMMENT '사용 기한',
    local_number  VARCHAR(50)  NULL COMMENT '현지 번호',
    call_sms      VARCHAR(50)  NULL COMMENT '통화 / 문자',
    hotspot       VARCHAR(50)  NULL COMMENT '핫스팟 / 테더링',
    usage_check   VARCHAR(50)  NULL COMMENT '사용량 조회',
    updated_at    DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP,
    PRIMARY KEY (seller_code, plan_type)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT '자사몰 eSIM 상품 스펙';
