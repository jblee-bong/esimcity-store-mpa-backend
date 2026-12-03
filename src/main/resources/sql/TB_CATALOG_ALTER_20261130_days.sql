-- 이미 SHOP_SETUP_ALL 을 돌린 DB 용: SKU 에 데일리 일수(esim_product_days) 추가 + MatchInfo 에서 채우기
-- (ESIMACCESS 데일리는 발급할 때 이 값을 periodNum 으로 보냄. 처음 복사 때 빠뜨림)

ALTER TABLE TB_CATALOG_SKU ADD COLUMN IF NOT EXISTS esim_product_days VARCHAR(10) NULL
    COMMENT '데일리 일수 (MatchInfo esim_product_days, ESIMACCESS 발급 시 periodNum)' AFTER esim_product_id;

-- 스마트스토어 옵션 → MatchInfo (주문 처리와 같은 조건) 에서, SKU 와 같은 공급사 상품인 행의 일수
UPDATE TB_CATALOG_SKU sk
JOIN (
    SELECT ls.sku_id, MAX(mi.esim_product_days) AS days, COUNT(DISTINCT mi.esim_product_days) AS kinds
    FROM TB_CHANNEL_LISTING_SKU ls
    JOIN TB_CHANNEL_LISTING l ON l.id = ls.listing_id
    JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.code <> 'SHOP'
    JOIN TB_CATALOG_SKU s2 ON s2.id = ls.sku_id
    JOIN TB_MATCH_INFO mi ON mi.option_id = ls.external_option_id AND mi.origin_product_no = l.external_product_no
         AND (mi.use_yn = 'Y' OR mi.esimFlag = 'Y') AND mi.del_yn = 'N'
         AND CONVERT(mi.esim_product_id USING utf8mb4) COLLATE utf8mb4_general_ci = s2.esim_product_id
    GROUP BY ls.sku_id
) x ON x.sku_id = sk.id
SET sk.esim_product_days = x.days;

-- 확인: 일수가 채워진 SKU 수 (공급사별)
SELECT esim_type, COUNT(*) AS skus, SUM(esim_product_days IS NOT NULL) AS with_days
FROM TB_CATALOG_SKU GROUP BY esim_type;

-- 확인: 같은 SKU 인데 스마트스토어 옵션마다 일수가 다른 것 (0행이어야 정상)
SELECT ls.sku_id, COUNT(DISTINCT mi.esim_product_days) AS kinds, GROUP_CONCAT(DISTINCT mi.esim_product_days) AS days
FROM TB_CHANNEL_LISTING_SKU ls
JOIN TB_CHANNEL_LISTING l ON l.id = ls.listing_id
JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.code <> 'SHOP'
JOIN TB_MATCH_INFO mi ON mi.option_id = ls.external_option_id AND mi.origin_product_no = l.external_product_no
     AND (mi.use_yn = 'Y' OR mi.esimFlag = 'Y') AND mi.del_yn = 'N'
GROUP BY ls.sku_id HAVING kinds > 1;
