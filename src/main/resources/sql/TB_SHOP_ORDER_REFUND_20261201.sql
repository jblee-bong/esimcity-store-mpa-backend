-- 자사몰 환불: 손님 신청 → 관리자 처리 (CityFi 와 같은 흐름). 1회 실행 (다시 돌려도 됨)
ALTER TABLE TB_SHOP_ORDER
    ADD COLUMN IF NOT EXISTS refund_status     VARCHAR(20)  NULL COMMENT 'REQUESTED / DONE / REJECTED' AFTER issue_error,
    ADD COLUMN IF NOT EXISTS refund_reason     VARCHAR(500) NULL COMMENT '손님 환불 사유' AFTER refund_status,
    ADD COLUMN IF NOT EXISTS refund_request_dt DATETIME     NULL AFTER refund_reason,
    ADD COLUMN IF NOT EXISTS refund_krw        INT          NOT NULL DEFAULT 0 COMMENT '환불한 결제 금액(누적)' AFTER refund_request_dt,
    ADD COLUMN IF NOT EXISTS refund_point      INT          NOT NULL DEFAULT 0 COMMENT '돌려준 포인트(누적)' AFTER refund_krw,
    ADD COLUMN IF NOT EXISTS refund_memo       VARCHAR(500) NULL COMMENT '관리자 메모·거절 사유' AFTER refund_point,
    ADD COLUMN IF NOT EXISTS refund_dt         DATETIME     NULL AFTER refund_memo;
ALTER TABLE TB_SHOP_ORDER MODIFY payment_status VARCHAR(20) NOT NULL COMMENT 'PAY_READY / POINT_ONLY / PAID / PAY_FAILED / PARTIAL_REFUNDED / REFUNDED / REFUND_FAILED';

-- 이미 자동 환불된 주문은 환불 금액 채우기
UPDATE TB_SHOP_ORDER SET refund_krw = pay_krw, refund_point = point_used, refund_status = 'DONE'
WHERE payment_status = 'REFUNDED' AND refund_krw = 0 AND refund_point = 0;
