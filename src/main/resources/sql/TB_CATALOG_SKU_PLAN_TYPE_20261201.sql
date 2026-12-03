-- 자사몰 요금제 탭 (데일리 / 무제한 / 총량제). plan_type NULL = 자동 (공급사 데일리 여부)
-- 1) 컬럼 추가
ALTER TABLE TB_CATALOG_SKU ADD COLUMN IF NOT EXISTS plan_type VARCHAR(20) NULL COMMENT 'NULL=자동 / DAILY / TOTAL / UNLIMITED' AFTER max_days;

-- 2) 미리 보기: 무제한으로 바뀔 옵션
SELECT cp.code, sk.option_name1, sk.option_name2, sk.option_name3, sk.option_name4, sk.plan_type
FROM TB_CATALOG_SKU sk JOIN TB_CATALOG_PRODUCT cp ON cp.id = sk.product_id
WHERE CONCAT_WS(' ', sk.option_name1, sk.option_name2, sk.option_name3, sk.option_name4) REGEXP '완전[[:space:]]*무제한'
ORDER BY cp.code;

-- 3) 옵션명에 "완전 무제한"(띄어쓰기 상관없이)이 있으면 무제한. 관리자가 이미 정한 값은 그대로. 여러 번 돌려도 같은 결과
UPDATE TB_CATALOG_SKU SET plan_type = 'UNLIMITED'
WHERE plan_type IS NULL
  AND CONCAT_WS(' ', option_name1, option_name2, option_name3, option_name4) REGEXP '완전[[:space:]]*무제한';

-- 4) 확인
SELECT plan_type, COUNT(*) FROM TB_CATALOG_SKU GROUP BY plan_type;
