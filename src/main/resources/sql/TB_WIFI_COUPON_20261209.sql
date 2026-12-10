-- 포켓와이파이 포인트 쿠폰 (와디즈 리워드 명함 카드 등). 한 번 등록하면 끝
CREATE TABLE IF NOT EXISTS TB_WIFI_COUPON (
    id         BIGINT       NOT NULL AUTO_INCREMENT,
    code       CHAR(12)     NOT NULL COMMENT '쿠폰번호 (대시 없이, 헷갈리는 0/O/1/I/L 제외)',
    batch_no   VARCHAR(20)  NOT NULL COMMENT '한 번에 만든 묶음',
    amount     INT          NOT NULL COMMENT '포인트',
    expire_dt  DATE         NOT NULL COMMENT '이 날까지 등록 가능',
    memo       VARCHAR(200) NULL     COMMENT '예: 와디즈 슈퍼얼리버드',
    admin_id   VARCHAR(100) NULL,
    member_id  BIGINT       NULL     COMMENT '등록한 회원',
    used_dt    DATETIME     NULL,
    regist_dt  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY (id),
    UNIQUE KEY uk_wifi_coupon_code (code),
    KEY idx_wifi_coupon_batch (batch_no)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='포켓와이파이 포인트 쿠폰';
