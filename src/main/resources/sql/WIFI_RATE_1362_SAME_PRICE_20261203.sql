-- 포켓와이파이 환율 1450 → 1362, 판매가는 그대로 (2026-12-03)
-- 판매가 = 원가$ × 환율 × (1 + 마진/100) 이므로 새 마진 = (1 + 기존 마진/100) × 1450 / 1362 × 100 - 100
-- 순서: 확인 → 마진 올리기 → 환율 내리기 (반대로 하면 그 사이 잠깐 싸게 팔림)

-- ===== 0. 확인 (실행 전) =====
-- 0-1. 현재 코드값: RATE 1450, MARGIN 30 이어야 함
SELECT code_cd, code_value FROM TB_CODE WHERE code_group = 'WIFI' AND code_cd IN ('RATE', 'MARGIN', 'EARN_RATE');

-- 0-2. 카테고리에 1달러 금액(usd_rate)이 따로 들어간 곳이 있으면 결과가 나옴 → 나오면 실행하지 말고 알려 주세요
SELECT id, name, usd_rate FROM TB_WIFI_CATEGORY WHERE usd_rate IS NOT NULL AND usd_rate > 0;

-- 0-3. 마진이 따로 들어간 카테고리 (바뀌기 전 값 기록용)
SELECT id, parent_id, name, margin_rate, total_margin_rate, period_rules
  FROM TB_WIFI_CATEGORY
 WHERE margin_rate IS NOT NULL OR total_margin_rate IS NOT NULL OR (period_rules IS NOT NULL AND period_rules <> '' AND period_rules <> '[]');


-- ===== 1. 마진 올리기 =====
START TRANSACTION;

-- 1-1. 기본 마진율 (30 → 38.40)
UPDATE TB_CODE
   SET code_value = ROUND((1 + code_value / 100) * 1450 / 1362 * 100 - 100, 2), modify_dt = NOW()
 WHERE code_group = 'WIFI' AND code_cd = 'MARGIN';

-- 1-2. 카테고리 마진율 (예: 한국 40 → 49.05)
UPDATE TB_WIFI_CATEGORY
   SET margin_rate = ROUND((1 + margin_rate / 100) * 1450 / 1362 * 100 - 100, 2)
 WHERE margin_rate IS NOT NULL;

-- 1-3. 카테고리 총량 마진율
UPDATE TB_WIFI_CATEGORY
   SET total_margin_rate = ROUND((1 + total_margin_rate / 100) * 1450 / 1362 * 100 - 100, 2)
 WHERE total_margin_rate IS NOT NULL;

-- 결과 확인 후 COMMIT (이상하면 ROLLBACK)
SELECT code_cd, code_value FROM TB_CODE WHERE code_group = 'WIFI' AND code_cd = 'MARGIN';
SELECT id, name, margin_rate, total_margin_rate FROM TB_WIFI_CATEGORY WHERE margin_rate IS NOT NULL OR total_margin_rate IS NOT NULL;
COMMIT;

-- 1-4. 기간별 마진 규칙 (2026-12-03 조회 결과 기준: 지역 11곳 같은 규칙 + 대한민국)
--      기존 문자열과 정확히 같은 행만 바뀜 → 다른 값이면 0건 (그 카테고리는 관리자 화면에서 직접)
START TRANSACTION;
UPDATE TB_WIFI_CATEGORY
   SET period_rules = '[{"from":3,"rate":40.53},{"from":7,"rate":36.27},{"from":15,"rate":32.01}]'
 WHERE period_rules = '[{"from":3,"rate":32},{"from":7,"rate":28},{"from":15,"rate":24}]';   -- 11건이어야 함
UPDATE TB_WIFI_CATEGORY
   SET period_rules = '[{"from":1,"rate":33.08},{"from":3,"rate":30.95},{"from":7,"rate":28.82},{"from":15,"rate":27.75}]'
 WHERE id = 9 AND period_rules = '[{"from":1,"rate":25.0},{"from":3,"rate":23.0},{"from":7,"rate":21.0},{"from":15,"rate":20.0}]';   -- 1건 (대한민국)
SELECT id, name, margin_rate, total_margin_rate, period_rules FROM TB_WIFI_CATEGORY
 WHERE margin_rate IS NOT NULL OR total_margin_rate IS NOT NULL OR (period_rules IS NOT NULL AND period_rules <> '' AND period_rules <> '[]');
COMMIT;


-- ===== 2. 환율 내리기 (1번 COMMIT 후) =====
UPDATE TB_CODE SET code_value = '1362', modify_dt = NOW()
 WHERE code_group = 'WIFI' AND code_cd = 'RATE';


-- ===== 3. 지난 주문 원가(원) 채우기 (TB_WIFI_ORDER_COST_KRW_20261203.sql 의 ALTER 를 먼저 실행했어야 함) =====
UPDATE TB_WIFI_ORDER o
  JOIN TB_CODE c ON c.code_group = 'WIFI' AND c.code_cd = 'RATE'
   SET o.usd_rate = c.code_value,
       o.cost_krw = ROUND(o.settlement_usd * c.code_value)
 WHERE o.cost_krw IS NULL AND o.settlement_usd IS NOT NULL;
