-- 자사몰 옵션명에서 스마트스토어용 안내 문구 제거 ("알림톡과 메일로 발송됩니다(주문시 메일 입력)" 등)
-- TB_CATALOG_SKU 만 고침. 스마트스토어 TB_PRODUCT_OPTION·주문 처리는 그대로. option_key(내부 구분값)도 그대로
-- 여러 번 돌려도 같은 결과

-- 1) 미리 보기: 어떤 값이 있는지 (여기 안 잡히는 변형 문구가 있으면 알려 주세요)
SELECT 1 AS col, option_name1 AS val, COUNT(*) AS cnt FROM TB_CATALOG_SKU WHERE option_name1 LIKE '%알림톡%' OR option_name1 LIKE '%메일%' GROUP BY option_name1
UNION ALL
SELECT 2, option_name2, COUNT(*) FROM TB_CATALOG_SKU WHERE option_name2 LIKE '%알림톡%' OR option_name2 LIKE '%메일%' GROUP BY option_name2
UNION ALL
SELECT 3, option_name3, COUNT(*) FROM TB_CATALOG_SKU WHERE option_name3 LIKE '%알림톡%' OR option_name3 LIKE '%메일%' GROUP BY option_name3
UNION ALL
SELECT 4, option_name4, COUNT(*) FROM TB_CATALOG_SKU WHERE option_name4 LIKE '%알림톡%' OR option_name4 LIKE '%메일%' GROUP BY option_name4;

-- 2) 지우기: "알림톡 … 발송 …(…메일…)" 형태 문구를 빼고, 남는 게 없으면 NULL
--    예) '알림톡과 메일로 발송됩니다(주문시 메일 입력)' → NULL
--        '1GB 알림톡과 메일로 발송됩니다(주문시 메일 입력)' → '1GB'
--        '[알림톡과 메일로 발송] 매일 2GB' → '매일 2GB'
UPDATE TB_CATALOG_SKU SET
    option_name1 = NULLIF(TRIM(REGEXP_REPLACE(option_name1, '[[:space:]]*[\\[(]?알림톡[^()\\[\\]]*발송[^[:space:]()\\[\\]]*(\\([^)]*\\))?[\\])]?', '')), ''),
    option_name2 = NULLIF(TRIM(REGEXP_REPLACE(option_name2, '[[:space:]]*[\\[(]?알림톡[^()\\[\\]]*발송[^[:space:]()\\[\\]]*(\\([^)]*\\))?[\\])]?', '')), ''),
    option_name3 = NULLIF(TRIM(REGEXP_REPLACE(option_name3, '[[:space:]]*[\\[(]?알림톡[^()\\[\\]]*발송[^[:space:]()\\[\\]]*(\\([^)]*\\))?[\\])]?', '')), ''),
    option_name4 = NULLIF(TRIM(REGEXP_REPLACE(option_name4, '[[:space:]]*[\\[(]?알림톡[^()\\[\\]]*발송[^[:space:]()\\[\\]]*(\\([^)]*\\))?[\\])]?', '')), '')
WHERE CONCAT_WS('|', option_name1, option_name2, option_name3, option_name4) LIKE '%알림톡%발송%';

-- 3) 확인: 0 이면 끝
SELECT COUNT(*) AS 남은건수 FROM TB_CATALOG_SKU WHERE CONCAT_WS('|', option_name1, option_name2, option_name3, option_name4) LIKE '%알림톡%발송%';
