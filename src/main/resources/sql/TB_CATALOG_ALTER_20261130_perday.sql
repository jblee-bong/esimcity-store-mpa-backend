-- ESIMACCESS 데일리(원가 표 api_purchase_item_is_daily = 1 인 것만, 총량제 제외): 자사몰에서는 손님이 일수를 고름 (옵션 하나 = 데이터 상품 하나, min_days ~ max_days)
-- 가격은 일수마다 원가에서 자동 계산 (원가 × 일수 × 장기 할인 × 일수 구간 weight). 최소가 × 일수가 아님
-- 고정 가격은 최소 일수에만 적용 (최저가 노출용) — 기존 최소 일수 옵션의 자사몰 고정 가격을 그대로 가져옴
-- 스마트스토어(일수별 옵션)는 그대로. 자사몰의 기존 일수별 옵션은 자사몰에서 삭제하고 합친 옵션 하나만 둠
-- (상품 마스터 SKU 는 스마트스토어 옵션이 가리키므로 남김)

ALTER TABLE TB_CATALOG_SKU
    ADD COLUMN IF NOT EXISTS min_days INT NULL COMMENT '일수 선택 옵션: 최소 일수 (ESIMACCESS 데일리)' AFTER esim_product_days,
    ADD COLUMN IF NOT EXISTS max_days INT NULL COMMENT '일수 선택 옵션: 최대 일수' AFTER min_days;

-- ① 미리보기: 합쳐질 묶음 (상품 × ESIMACCESS 상품ID). 새 옵션은 1~365일 선택. 새 옵션 이름 = 가장 짧은 일수 옵션의 옵션명1 (관리자에서 수정 가능)
SELECT cp.code, sk.esim_product_id,
       MIN(CAST(sk.esim_product_days AS UNSIGNED)) AS old_min_days, MAX(CAST(sk.esim_product_days AS UNSIGNED)) AS old_max_days,
       COUNT(*) AS old_options, SUBSTRING_INDEX(GROUP_CONCAT(sk.option_name1 ORDER BY CAST(sk.esim_product_days AS UNSIGNED)), ',', 1) AS new_name,
       GROUP_CONCAT(DISTINCT CONCAT(sk.option_name1, ' / ', IFNULL(sk.option_name2, '')) ORDER BY sk.id SEPARATOR '  ·  ') AS sample
FROM TB_CHANNEL_LISTING_SKU ls
JOIN TB_CHANNEL_LISTING l ON l.id = ls.listing_id
JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.code = 'SHOP'
JOIN TB_CATALOG_SKU sk ON sk.id = ls.sku_id
JOIN TB_CATALOG_PRODUCT cp ON cp.id = sk.product_id
JOIN (SELECT CONVERT(api_purchase_item_procut_id USING utf8mb4) COLLATE utf8mb4_general_ci AS api_id
      FROM TB_API_PURCHASE_ITEM WHERE api_purchase_item_type = 'ESIMACCESS' AND api_purchase_item_is_daily = 1
      GROUP BY api_purchase_item_procut_id) dly ON dly.api_id = sk.esim_product_id
WHERE sk.esim_type = '07' AND sk.esim_product_days REGEXP '^[0-9]+$' AND sk.min_days IS NULL
GROUP BY cp.code, sk.product_id, sk.esim_product_id
ORDER BY cp.code;

-- ② 합친 옵션 만들기 (옵션명2 = '일수 선택', 1~365일, 키 겹치면 건너뜀)
INSERT IGNORE INTO TB_CATALOG_SKU (product_id, option_key, option_name1, option_name2, esim_type, esim_product_id, min_days, max_days)
SELECT g.product_id, CONCAT_WS('|', g.name1, '일수 선택', '', ''), g.name1, '일수 선택', '07', g.esim_product_id, 1, 365
FROM (
    SELECT sk.product_id, sk.esim_product_id,
           SUBSTRING_INDEX(GROUP_CONCAT(sk.option_name1 ORDER BY CAST(sk.esim_product_days AS UNSIGNED)), ',', 1) AS name1
    FROM TB_CHANNEL_LISTING_SKU ls
    JOIN TB_CHANNEL_LISTING l ON l.id = ls.listing_id
    JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.code = 'SHOP'
    JOIN TB_CATALOG_SKU sk ON sk.id = ls.sku_id
    JOIN (SELECT CONVERT(api_purchase_item_procut_id USING utf8mb4) COLLATE utf8mb4_general_ci AS api_id
      FROM TB_API_PURCHASE_ITEM WHERE api_purchase_item_type = 'ESIMACCESS' AND api_purchase_item_is_daily = 1
      GROUP BY api_purchase_item_procut_id) dly ON dly.api_id = sk.esim_product_id
WHERE sk.esim_type = '07' AND sk.esim_product_days REGEXP '^[0-9]+$' AND sk.min_days IS NULL
    GROUP BY sk.product_id, sk.esim_product_id
) g;

-- ③ 자사몰에 합친 옵션 연결 (사용). 가격 = 기존 1일 옵션의 자사몰 고정 가격(있으면, 최저가 유지) → 1일에만 적용. 1일 옵션이 없었으면 자동
INSERT INTO TB_CHANNEL_LISTING_SKU (listing_id, sku_id, external_option_id, price, usable)
SELECT l.id, sk.id, NULL,
       (SELECT MIN(ols.price) FROM TB_CHANNEL_LISTING_SKU ols JOIN TB_CATALOG_SKU osk ON osk.id = ols.sku_id
        WHERE ols.listing_id = l.id AND osk.esim_product_id = sk.esim_product_id AND osk.min_days IS NULL
          AND osk.esim_product_days REGEXP '^[0-9]+$' AND CAST(osk.esim_product_days AS UNSIGNED) = 1), 1
FROM TB_CATALOG_SKU sk
JOIN TB_CHANNEL_LISTING l ON l.product_id = sk.product_id
JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.code = 'SHOP'
WHERE sk.min_days IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM TB_CHANNEL_LISTING_SKU x WHERE x.listing_id = l.id AND x.sku_id = sk.id);

-- ④ 자사몰의 기존 일수별 ESIMACCESS 옵션 삭제 (합친 옵션이 만들어진 것만. 스마트스토어 행·상품 마스터 SKU 는 그대로)
DELETE ls FROM TB_CHANNEL_LISTING_SKU ls
JOIN TB_CHANNEL_LISTING l ON l.id = ls.listing_id
JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.code = 'SHOP'
JOIN TB_CATALOG_SKU sk ON sk.id = ls.sku_id
JOIN (SELECT CONVERT(api_purchase_item_procut_id USING utf8mb4) COLLATE utf8mb4_general_ci AS api_id
      FROM TB_API_PURCHASE_ITEM WHERE api_purchase_item_type = 'ESIMACCESS' AND api_purchase_item_is_daily = 1
      GROUP BY api_purchase_item_procut_id) dly ON dly.api_id = sk.esim_product_id
WHERE sk.esim_type = '07' AND sk.esim_product_days REGEXP '^[0-9]+$' AND sk.min_days IS NULL
  AND EXISTS (SELECT 1 FROM TB_CATALOG_SKU m WHERE m.product_id = sk.product_id AND m.esim_product_id = sk.esim_product_id AND m.min_days IS NOT NULL);

-- 확인: 합친 옵션 수 / 자사몰에 남은 일수별 ESIMACCESS 옵션 (합친 상품은 0 이어야 정상)
SELECT (SELECT COUNT(*) FROM TB_CATALOG_SKU WHERE min_days IS NOT NULL) AS per_day_options,
       (SELECT COUNT(*) FROM TB_CHANNEL_LISTING_SKU ls JOIN TB_CHANNEL_LISTING l ON l.id = ls.listing_id
          JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.code = 'SHOP' JOIN TB_CATALOG_SKU sk ON sk.id = ls.sku_id
        JOIN (SELECT CONVERT(api_purchase_item_procut_id USING utf8mb4) COLLATE utf8mb4_general_ci AS api_id
              FROM TB_API_PURCHASE_ITEM WHERE api_purchase_item_type = 'ESIMACCESS' AND api_purchase_item_is_daily = 1
              GROUP BY api_purchase_item_procut_id) dly ON dly.api_id = sk.esim_product_id
        WHERE sk.esim_type = '07' AND sk.min_days IS NULL AND sk.esim_product_days REGEXP '^[0-9]+$') AS remaining_day_options;
