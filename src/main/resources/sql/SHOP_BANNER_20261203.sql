-- 자사몰 홈 이미지 배너 (2026-12-03). 관리자 자사몰 → 홈 배너에서 추가·수정·삭제
-- 홈 검색 영역 바로 아래 카드 슬라이드. 켜짐 + 기간 안인 배너가 순서대로 5초마다 넘어감 (1개면 고정)
CREATE TABLE IF NOT EXISTS TB_SHOP_BANNER (
    id               BIGINT       NOT NULL AUTO_INCREMENT,
    title            VARCHAR(100) NOT NULL COMMENT '배너 이름 (이미지 설명 alt)',
    image_url        VARCHAR(255) NOT NULL COMMENT 'PC 이미지 1200x300',
    mobile_image_url VARCHAR(255) NOT NULL DEFAULT '' COMMENT '모바일 이미지 750x375 (빈값 = PC 이미지)',
    url              VARCHAR(255) NOT NULL DEFAULT '' COMMENT '누르면 갈 링크 (빈값 = 링크 없음)',
    use_yn           CHAR(1)      NOT NULL DEFAULT 'Y' COMMENT '보이기',
    sort_order       INT          NOT NULL DEFAULT 0 COMMENT '작은 숫자 먼저',
    start_dt         DATETIME     NULL COMMENT '이때부터 (NULL = 바로)',
    end_dt           DATETIME     NULL COMMENT '이때까지 (NULL = 계속)',
    regist_dt        DATETIME     NOT NULL,
    modify_dt        DATETIME     NOT NULL,
    PRIMARY KEY (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4 COMMENT = '자사몰 홈 이미지 배너';
