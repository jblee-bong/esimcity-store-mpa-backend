-- 상품 이미지만 다시 가져오기: TB_PRODUCT.representative_image_url → TB_CHANNEL_LISTING.image_url
-- 이름·가격·옵션·노출은 그대로. 원본 이미지가 비어 있으면 건드리지 않음. 여러 번 돌려도 됨
-- ⚠️ 자사몰 관리자에서 직접 바꾼 대표 이미지도 원본(네이버) 이미지로 덮어씀

-- 1) 외부 판매처(스토어별): 자기 스토어 상품번호의 이미지
UPDATE TB_CHANNEL_LISTING l
JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.store_id IS NOT NULL
JOIN TB_PRODUCT p ON p.store_id = ch.store_id AND p.origin_product_no = l.external_product_no
SET l.image_url = p.representative_image_url
WHERE NULLIF(TRIM(p.representative_image_url), '') IS NOT NULL;

-- 2) 자사몰: 처음 만들 때처럼 대표 네이버 스토어(가장 낮은 id)의 같은 상품 이미지
SET @main_store = (SELECT MIN(id) FROM TB_STORE WHERE IFNULL(platform, 'naver') = 'naver');
SET @shop = (SELECT id FROM TB_CHANNEL WHERE code = 'SHOP');

UPDATE TB_CHANNEL_LISTING sl
JOIN (
    SELECT l.product_id, MIN(l.id) AS listing_id
    FROM TB_CHANNEL_LISTING l JOIN TB_CHANNEL ch ON ch.id = l.channel_id AND ch.store_id = @main_store
    GROUP BY l.product_id
) m ON m.product_id = sl.product_id
JOIN TB_CHANNEL_LISTING ml ON ml.id = m.listing_id
SET sl.image_url = ml.image_url
WHERE sl.channel_id = @shop AND NULLIF(TRIM(ml.image_url), '') IS NOT NULL;

-- 확인: 자사몰 상품 중 이미지 없는 것 (0이 아니면 원본에도 이미지가 없는 상품)
SELECT cp.code, sl.name FROM TB_CHANNEL_LISTING sl JOIN TB_CATALOG_PRODUCT cp ON cp.id = sl.product_id
WHERE sl.channel_id = @shop AND NULLIF(TRIM(sl.image_url), '') IS NULL;
