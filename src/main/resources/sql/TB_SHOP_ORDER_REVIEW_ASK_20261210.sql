-- 자사몰 리뷰 요청 알림톡 (2026-12-10). 백엔드 배포 전에 실행
-- 구매 7일 뒤 리뷰 안 쓴 주문에 SH_REVIEW_ASK 1회. 보낸 시각을 남겨 두 번 안 보냄
ALTER TABLE TB_SHOP_ORDER ADD COLUMN IF NOT EXISTS review_ask_dt DATETIME NULL COMMENT '리뷰 요청 알림톡 보낸 시각';
