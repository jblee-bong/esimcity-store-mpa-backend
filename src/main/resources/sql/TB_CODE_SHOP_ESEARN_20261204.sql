-- eSIM 구매 적립률 % (관리자 자사몰 → 리뷰 관리 상단에서 바꿈). 없으면 코드 기본값 1%
INSERT INTO TB_CODE (code_cd, code_group, code_prefix, code_name, code_sub_name, code_order, regist_dt, modify_dt, del_yn, use_yn, code_value)
SELECT 'ESEARN', 'SHOP', '', 'eSIM 구매 적립 %', '', 5, NOW(), NOW(), 'N', 'Y', '1'
WHERE NOT EXISTS (SELECT 1 FROM TB_CODE c WHERE c.code_group = 'SHOP' AND c.code_cd = 'ESEARN');
