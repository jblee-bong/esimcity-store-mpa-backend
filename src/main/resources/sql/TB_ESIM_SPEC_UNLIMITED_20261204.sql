-- 스펙에 무제한(UNLIMITED) 추가. 관리자 [스펙 편집]에서 무제한 칸을 켜고 입력 (원본 HTML 에 무제한이 있는 건 아루바뿐)
ALTER TABLE TB_ESIM_SPEC MODIFY plan_type VARCHAR(10) NOT NULL COMMENT 'DAILY / UNLIMITED / TOTAL';
INSERT IGNORE INTO TB_ESIM_SPEC (seller_code, plan_type, title, carrier, network, day_count, data_reset, topup, after_quota, install_where, valid_period, local_number, call_sms, hotspot, usage_check)
VALUES ('TS 아루바', 'UNLIMITED', '아루바', 'Digicel', '4G(LTE)', '여행지 도착 후 24시간', NULL, NULL, '5Mbps 무제한', '모두 가능', '발권 후 90일', '없음', '불가능', '불가능', '가능');

-- 무제한 옵션이 있는 나머지 상품: 데일리 스펙을 복사하고 데이터 리셋 '없음', 핫스팟 '불가능'로 바꿈 (이미 있으면 건너뜀). 소진 시 속도는 비워 둠: 홈페이지가 옵션 이름에서 자동 (1GB + 10Mbps → 평균 10Mbps, 속도 없으면 초고속 완전 무제한)
-- 미리 보기: 아래 SELECT 만 먼저 돌려 보면 들어갈 상품 목록이 나옴
INSERT IGNORE INTO TB_ESIM_SPEC (seller_code, plan_type, title, carrier, network, day_count, data_reset, topup, after_quota, install_where, valid_period, local_number, call_sms, hotspot, usage_check)
SELECT d.seller_code, 'UNLIMITED', d.title, d.carrier, d.network, d.day_count, '없음', d.topup, NULL, d.install_where, d.valid_period, d.local_number, d.call_sms, '불가능', d.usage_check
FROM TB_ESIM_SPEC d
WHERE d.plan_type = 'DAILY'
  AND d.seller_code IN (
      SELECT cp.code
      FROM TB_CHANNEL_LISTING l
      JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.code = 'SHOP'
      JOIN TB_CATALOG_PRODUCT cp ON cp.id = l.product_id
      JOIN TB_CHANNEL_LISTING_SKU ls ON ls.listing_id = l.id
      JOIN TB_CATALOG_SKU sk ON sk.id = ls.sku_id
      WHERE sk.plan_type = 'UNLIMITED');
