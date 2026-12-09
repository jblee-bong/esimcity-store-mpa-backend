-- 유입 경로 (홈페이지 첫 방문 때 쿠키 esc_src 에 저장 → 가입·주문 때 같이 저장)
ALTER TABLE TB_WIFI_MEMBER ADD COLUMN join_source VARCHAR(40) NULL COMMENT '가입 유입 경로 (chatgpt, google, google_ads, naver, direct ...)';
ALTER TABLE TB_SHOP_ORDER ADD COLUMN source VARCHAR(40) NULL COMMENT '주문 유입 경로';
