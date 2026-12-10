-- 포켓와이파이 자동충전 (설계: private-document2/이심시티/_docs/포켓와이파이/자동충전_설계_20261210.md)
-- 장비마다 ACTIVE 1개. 카드번호는 저장 안 함 (PayUp 빌링키만)
CREATE TABLE IF NOT EXISTS TB_WIFI_SUBSCRIPTION (
    id              BIGINT       NOT NULL AUTO_INCREMENT,
    member_id       BIGINT       NOT NULL,
    device_sn       VARCHAR(32)  NOT NULL,
    product_code    VARCHAR(100) NOT NULL,
    order_period    INT          NOT NULL DEFAULT 1,
    status          VARCHAR(10)  NOT NULL DEFAULT 'READY' COMMENT 'READY(카드등록 전)/ACTIVE/CANCELED',
    first_order_id  BIGINT       NOT NULL COMMENT '자동충전을 켠 첫 주문',
    last_order_id   BIGINT       NULL     COMMENT '지켜보는 요금제(가장 최근 자동충전 주문)',
    ready_tid       VARCHAR(40)  NULL     COMMENT '카드등록 준비 응답 Moid (돌아올 때 구독 찾기용)',
    bill_key        VARCHAR(100) NULL,
    bill_order_no   VARCHAR(20)  NULL     COMMENT '빌링키 발급 때 주문번호 (삭제 API 에 필요)',
    card_name       VARCHAR(50)  NULL,
    fail_count      INT          NOT NULL DEFAULT 0,
    next_retry_dt   DATETIME     NULL     COMMENT '결제 실패 시 다음 재시도 (10분 간격, 1시간)',
    retry_reason    VARCHAR(10)  NULL,
    cancel_reason   VARCHAR(20)  NULL     COMMENT 'USER/PAY_FAIL/REFUND/CARD_FAIL/NO_PRODUCT',
    regist_dt       DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    active_dt       DATETIME     NULL,
    cancel_dt       DATETIME     NULL,
    PRIMARY KEY (id),
    UNIQUE KEY uk_wifi_sub_ready_tid (ready_tid),
    KEY idx_wifi_sub_device (device_sn, status),
    KEY idx_wifi_sub_member (member_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COMMENT='포켓와이파이 자동충전';

ALTER TABLE TB_WIFI_ORDER
    ADD COLUMN IF NOT EXISTS subscription_id BIGINT      NULL COMMENT '자동충전 주문이면 구독 id (PG 취소는 빌링 API)',
    ADD COLUMN IF NOT EXISTS auto_reason     VARCHAR(10) NULL COMMENT 'FIRST/PERIOD/DATA/RECOVER',
    ADD COLUMN IF NOT EXISTS data_usage_mb   INT         NULL COMMENT 'TUGE 요금제 누적 사용량(MB), 매시간 갱신',
    ADD COLUMN IF NOT EXISTS auto_notice_dt  DATETIME    NULL COMMENT '자동결제 예정(D-3) 알림 보낸 시각',
    ADD KEY IF NOT EXISTS idx_wifi_order_sub (subscription_id);
