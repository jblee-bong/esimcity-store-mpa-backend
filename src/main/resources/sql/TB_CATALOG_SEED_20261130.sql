-- 1회 복사: TB_STORE / TB_PRODUCT / TB_PRODUCT_OPTION / TB_MATCH_INFO → 상품 마스터 + 판매처 구조
-- 전부 그대로 (판매중지·숨김 옵션·MatchInfo 없는 옵션 포함, 상태 유지). 가격 = 스마트스토어 가격 그대로
-- ⚠️ TB_CATALOG_20261130.sql 실행 후, 새 테이블이 비어 있을 때 한 번만 실행

-- 앞에서 중간에 멈춘 실행이 남긴 임시 테이블 정리 (같은 접속에서 다시 돌릴 때)
DROP TEMPORARY TABLE IF EXISTS tmp_src;
DROP TEMPORARY TABLE IF EXISTS tmp_match;

-- MatchInfo: 주문 처리(selectMatchInfoByOrder)와 같은 조건의 행
CREATE TEMPORARY TABLE tmp_match AS
SELECT option_id, origin_product_no, MAX(esim_type) AS esim_type, MAX(esim_product_id) AS esim_product_id, MAX(esim_product_days) AS esim_product_days, COUNT(*) AS cnt
FROM TB_MATCH_INFO
WHERE (use_yn = 'Y' OR esimFlag = 'Y') AND del_yn = 'N'
GROUP BY option_id, origin_product_no;

-- 상품·옵션 원본을 한 줄로 (판매자상품코드 없으면 P{상품번호})
CREATE TEMPORARY TABLE tmp_src AS
SELECT s.id AS store_id,
       IFNULL(s.platform, 'naver') AS platform,
       p.origin_product_no,
       IFNULL(NULLIF(TRIM(p.origin_product_seller_management_code), ''), CONCAT('P', p.origin_product_no)) AS code,
       p.product_name, p.representative_image_url, p.status_type,
       IFNULL(p.discounted_price, p.sale_price) AS base_price,
       o.option_id, o.option_name1, o.option_name2, o.option_name3, o.option_name4, o.price AS option_price, o.usable,
       CONCAT_WS('|', IFNULL(o.option_name1, ''), IFNULL(o.option_name2, ''), IFNULL(o.option_name3, ''), IFNULL(o.option_name4, '')) AS option_key,
       m.esim_type, m.esim_product_id, m.esim_product_days
FROM TB_PRODUCT p
JOIN TB_STORE s ON s.id = p.store_id
LEFT JOIN TB_PRODUCT_OPTION o ON o.origin_product_no = p.origin_product_no AND o.store_id = p.store_id
LEFT JOIN tmp_match m ON m.option_id = o.option_id AND m.origin_product_no = p.origin_product_no;

-- 기존 테이블(TB_PRODUCT 등)의 문자셋·정렬이 새 테이블과 달라도 비교되게 새 테이블과 같은 정렬로 맞춤 (Illegal mix of collations 방지)
ALTER TABLE tmp_src CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;
ALTER TABLE tmp_match CONVERT TO CHARACTER SET utf8mb4 COLLATE utf8mb4_general_ci;

-- 1) 판매처: 스토어마다 1개 + 자사몰
INSERT INTO TB_CHANNEL (code, name, platform, store_id)
SELECT CONCAT('STORE_', id), store_name, IFNULL(platform, 'naver'), id FROM TB_STORE;
INSERT INTO TB_CHANNEL (code, name, platform, store_id) VALUES ('SHOP', '이심시티 자사몰', 'shop', NULL);

-- 2) 상품: 판매자상품코드 하나당 1개. 이름은 네이버 → 스토어 id 낮은 순으로 먼저 나온 것
INSERT IGNORE INTO TB_CATALOG_PRODUCT (product_type, code, name)
SELECT 'ESIM', code, product_name FROM tmp_src
ORDER BY platform <> 'naver', store_id, origin_product_no;

-- 3) SKU: 상품 × 옵션명 조합. 발급 연결은 네이버 → 스토어 id 낮은 순, MatchInfo 있는 행 먼저
INSERT IGNORE INTO TB_CATALOG_SKU (product_id, option_key, option_name1, option_name2, option_name3, option_name4, esim_type, esim_product_id, esim_product_days)
SELECT cp.id, t.option_key, t.option_name1, t.option_name2, t.option_name3, t.option_name4, t.esim_type, t.esim_product_id, t.esim_product_days
FROM tmp_src t JOIN TB_CATALOG_PRODUCT cp ON cp.code = t.code
WHERE t.option_id IS NOT NULL
ORDER BY t.esim_product_id IS NULL, t.platform <> 'naver', t.store_id, t.option_id;

-- 4) 판매처 × 상품 (외부 판매처)
INSERT INTO TB_CHANNEL_LISTING (channel_id, product_id, external_product_no, name, image_url, status_type, visible_yn)
SELECT DISTINCT ch.id, cp.id, t.origin_product_no, t.product_name, t.representative_image_url, t.status_type, 'Y'
FROM tmp_src t
JOIN TB_CHANNEL ch ON ch.store_id = t.store_id
JOIN TB_CATALOG_PRODUCT cp ON cp.code = t.code;

-- 5) 판매처 × SKU (외부 판매처): 옵션번호·가격(기본가 + 옵션 추가금)·사용 여부
INSERT INTO TB_CHANNEL_LISTING_SKU (listing_id, sku_id, external_option_id, price, usable)
SELECT l.id, sk.id, t.option_id, t.base_price + IFNULL(t.option_price, 0), IFNULL(t.usable, 1)
FROM tmp_src t
JOIN TB_CHANNEL ch ON ch.store_id = t.store_id
JOIN TB_CATALOG_PRODUCT cp ON cp.code = t.code
JOIN TB_CHANNEL_LISTING l ON l.channel_id = ch.id AND l.product_id = cp.id AND l.external_product_no = t.origin_product_no
JOIN TB_CATALOG_SKU sk ON sk.product_id = cp.id AND sk.option_key = t.option_key
WHERE t.option_id IS NOT NULL;

-- 6) 자사몰: 대표 네이버 스토어(가장 낮은 id)의 상품·SKU를 그대로 복사, 처음엔 숨김(visible_yn = N)
SET @main_store = (SELECT MIN(id) FROM TB_STORE WHERE IFNULL(platform, 'naver') = 'naver');
SET @shop = (SELECT id FROM TB_CHANNEL WHERE code = 'SHOP');

INSERT INTO TB_CHANNEL_LISTING (channel_id, product_id, external_product_no, name, image_url, status_type, visible_yn)
SELECT @shop, l.product_id, NULL, l.name, l.image_url, l.status_type, 'N'
FROM TB_CHANNEL_LISTING l JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.store_id = @main_store
WHERE l.id = (SELECT MIN(l2.id) FROM TB_CHANNEL_LISTING l2 WHERE l2.channel_id = l.channel_id AND l2.product_id = l.product_id);

INSERT INTO TB_CHANNEL_LISTING_SKU (listing_id, sku_id, external_option_id, price, usable)
SELECT sl.id, ls.sku_id, NULL, MIN(ls.price), MAX(ls.usable)
FROM TB_CHANNEL_LISTING sl
JOIN TB_CHANNEL_LISTING l ON l.product_id = sl.product_id
JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.store_id = @main_store
JOIN TB_CHANNEL_LISTING_SKU ls ON ls.listing_id = l.id
WHERE sl.channel_id = @shop
GROUP BY sl.id, ls.sku_id;

-- ── 확인 (결과를 봐 주세요) ─────────────────────────────────────────────
-- a) 원본과 개수 비교: 외부 판매처 옵션 수 = 원본 옵션 수 이어야 함
SELECT (SELECT COUNT(*) FROM TB_PRODUCT_OPTION o JOIN TB_PRODUCT p ON p.origin_product_no = o.origin_product_no AND p.store_id = o.store_id) AS src_options,
       (SELECT COUNT(*) FROM TB_CHANNEL_LISTING_SKU ls JOIN TB_CHANNEL_LISTING l ON l.id = ls.listing_id JOIN TB_CHANNEL c ON c.id = l.channel_id WHERE c.code <> 'SHOP') AS copied_options,
       (SELECT COUNT(*) FROM TB_PRODUCT) AS src_products,
       (SELECT COUNT(*) FROM TB_CHANNEL_LISTING l JOIN TB_CHANNEL c ON c.id = l.channel_id WHERE c.code <> 'SHOP') AS copied_listings,
       (SELECT COUNT(*) FROM TB_CATALOG_PRODUCT) AS catalog_products,
       (SELECT COUNT(*) FROM TB_CATALOG_SKU) AS catalog_skus;

-- b) 옵션 하나에 MatchInfo 가 2개 이상 (주문 처리에서도 문제될 수 있음)
SELECT * FROM tmp_match WHERE cnt > 1;

-- c) 같은 SKU 인데 판매처마다 발급 연결이 다른 것 (SKU 에는 네이버 쪽 값이 들어감)
SELECT cp.code, sk.option_key, sk.esim_type, sk.esim_product_id, t.store_id, t.esim_type AS other_type, t.esim_product_id AS other_id
FROM tmp_src t
JOIN TB_CATALOG_PRODUCT cp ON cp.code = t.code
JOIN TB_CATALOG_SKU sk ON sk.product_id = cp.id AND sk.option_key = t.option_key
WHERE t.esim_product_id IS NOT NULL
  AND (NOT (sk.esim_type <=> t.esim_type) OR NOT (sk.esim_product_id <=> t.esim_product_id) OR NOT (sk.esim_product_days <=> t.esim_product_days));

-- d) 자사몰 SKU 가격이 옵션마다 다른 경우 (같은 판매자코드로 네이버 상품이 2개 이상) — MIN 가격을 넣었음
SELECT cp.code, sk.option_key, COUNT(DISTINCT ls.price) AS price_kinds, MIN(ls.price), MAX(ls.price)
FROM TB_CHANNEL_LISTING_SKU ls
JOIN TB_CHANNEL_LISTING l ON l.id = ls.listing_id JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.store_id = @main_store
JOIN TB_CATALOG_SKU sk ON sk.id = ls.sku_id JOIN TB_CATALOG_PRODUCT cp ON cp.id = sk.product_id
GROUP BY cp.code, sk.option_key HAVING price_kinds > 1;

DROP TEMPORARY TABLE tmp_src;
DROP TEMPORARY TABLE tmp_match;
