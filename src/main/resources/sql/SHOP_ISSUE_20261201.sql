-- 자사몰 발급 연결: 결제 완료 주문을 TB_ORDER(자사몰 스토어)로 넘겨 NaverSmsTasklet 이 발급·발송
-- 1회만 실행. 실행 전 @src_store 를 발신번호·알림톡·메일 설정을 빌려올 스마트스토어 TB_STORE.id 로 바꿔 주세요

ALTER TABLE TB_SHOP_ORDER ADD COLUMN IF NOT EXISTS order_id BIGINT NULL COMMENT '발급용 TB_ORDER.id' AFTER sku_id;
ALTER TABLE TB_SHOP_ORDER MODIFY issue_status VARCHAR(20) NOT NULL DEFAULT 'READY' COMMENT 'READY / DONE / CHECK(관리자 확인) / FAILED';

SET @src_store = 0; -- ← 스마트스토어 TB_STORE.id

-- 스마트스토어 행을 복사해 자사몰 스토어를 만듦 (네이버 API 키는 비움 → 네이버·쿠팡 연동 배치는 platform=shop 을 건너뜀)
DROP TEMPORARY TABLE IF EXISTS tmp_shop_store;
CREATE TEMPORARY TABLE tmp_shop_store AS SELECT * FROM TB_STORE WHERE id = @src_store;
UPDATE tmp_shop_store SET id = (SELECT MAX(id) + 1 FROM TB_STORE), store_name = '자사몰', platform = 'shop',
                          client_id = NULL, client_secret = NULL, vendor_id = NULL;
INSERT INTO TB_STORE SELECT * FROM tmp_shop_store
WHERE NOT EXISTS (SELECT 1 FROM TB_STORE WHERE platform = 'shop' AND del_yn = 'N');
DROP TEMPORARY TABLE tmp_shop_store;

-- 확인: 한 줄 나와야 함
SELECT id, store_name, platform, del_yn FROM TB_STORE WHERE platform = 'shop';
