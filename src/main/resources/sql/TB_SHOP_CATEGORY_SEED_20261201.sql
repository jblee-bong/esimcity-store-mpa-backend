-- 자사몰 카테고리: 지역 > 나라 (여러 나라 상품은 지역 아래 "패키지"). 생성: scripts/shop_category_seed.py
-- 1회 실행. 카테고리는 상품이 있는 나라만 만듦. 새 나라·수정은 관리자 자사몰 상품 화면에서

CREATE TABLE IF NOT EXISTS TB_SHOP_CATEGORY (
    id         BIGINT AUTO_INCREMENT PRIMARY KEY,
    parent_id  BIGINT       NULL COMMENT 'NULL = 지역, 값 = 나라·패키지',
    name       VARCHAR(100) NOT NULL,
    sort       INT          NOT NULL DEFAULT 0,
    popular_yn CHAR(1)      NOT NULL DEFAULT 'N' COMMENT '인기 탭에 보임',
    use_yn     CHAR(1)      NOT NULL DEFAULT 'Y',
    regist_dt  DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    KEY idx_shop_category_parent (parent_id),
    UNIQUE KEY uk_shop_category (parent_id, name)
) DEFAULT CHARSET = utf8mb4 COLLATE = utf8mb4_general_ci COMMENT '자사몰 카테고리';

ALTER TABLE TB_CATALOG_PRODUCT ADD COLUMN IF NOT EXISTS category_id BIGINT NULL COMMENT 'TB_SHOP_CATEGORY.id (나라 또는 패키지)' AFTER product_type;

-- 지역
INSERT INTO TB_SHOP_CATEGORY (parent_id, name, sort) SELECT NULL, '아시아', 1 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아');
INSERT INTO TB_SHOP_CATEGORY (parent_id, name, sort) SELECT NULL, '유럽', 2 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽');
INSERT INTO TB_SHOP_CATEGORY (parent_id, name, sort) SELECT NULL, '미주', 3 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주');
INSERT INTO TB_SHOP_CATEGORY (parent_id, name, sort) SELECT NULL, '중동·아프리카', 4 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카');
INSERT INTO TB_SHOP_CATEGORY (parent_id, name, sort) SELECT NULL, '오세아니아', 5 FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '오세아니아');

-- 나라·패키지 (지역 안에서 이름순, 패키지는 맨 뒤)
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '네팔', 1, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '대만', 2, 'Y' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '대한민국', 3, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '동티모르', 4, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '라오스', 5, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '말레이시아', 6, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '몰디브', 7, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '몽골', 8, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '방글라데시', 9, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '베트남', 10, 'Y' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '스리랑카', 11, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '싱가포르', 12, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '인도', 13, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '인도네시아', 14, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '일본', 15, 'Y' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '중국', 16, 'Y' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '캄보디아', 17, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '태국', 18, 'Y' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '필리핀', 19, 'Y' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '홍콩', 20, 'Y' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '패키지', 999, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '아시아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '그리스', 1, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '네덜란드', 2, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '노르웨이', 3, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '덴마크', 4, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '독일', 5, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '러시아', 6, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '루마니아', 7, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '몬테네그로', 8, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '벨기에', 9, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '불가리아', 10, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '스웨덴', 11, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '스위스', 12, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '스페인', 13, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '슬로바키아', 14, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '아이슬란드', 15, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '아일랜드', 16, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '영국', 17, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '오스트리아', 18, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '이탈리아', 19, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '체코', 20, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '코소보', 21, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '크로아티아', 22, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '키프로스', 23, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '튀르키예', 24, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '포르투갈', 25, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '폴란드', 26, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '프랑스', 27, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '핀란드', 28, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '헝가리', 29, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '패키지', 999, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '유럽';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '도미니카공화국', 1, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '멕시코', 2, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '미국', 3, 'Y' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '브라질', 4, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '아루바', 5, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '아르헨티나', 6, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '칠레', 7, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '캐나다', 8, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '코스타리카', 9, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '콜롬비아', 10, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '파나마', 11, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '페루', 12, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '패키지', 999, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '미주';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '남아공', 1, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '모로코', 2, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '모리셔스', 3, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '바레인', 4, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '사우디아라비아', 5, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '아랍에미리트', 6, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '오만', 7, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '요르단', 8, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '이스라엘', 9, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '이집트', 10, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '카타르', 11, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '케냐', 12, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '콩고민주공화국', 13, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '탄자니아', 14, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '패키지', 999, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '중동·아프리카';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '괌·사이판', 1, 'Y' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '오세아니아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '뉴질랜드', 2, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '오세아니아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '사모아', 3, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '오세아니아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '피지', 4, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '오세아니아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '호주', 5, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '오세아니아';
INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, '패키지', 999, 'N' FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = '오세아니아';

-- 상품 → 카테고리 (이미 정한 상품은 그대로)
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '그리스' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 그리스' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '네덜란드' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 네덜란드' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '네팔' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'EA 네팔' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '노르웨이' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 노르웨이' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '덴마크' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 덴마크' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '도미니카공화국' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'EA 도미니카공화국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '독일' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 독일' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '러시아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 러시아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '루마니아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 루마니아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '몬테네그로' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 몬테네그로' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '벨기에' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 벨기에' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '불가리아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 불가리아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '브라질' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'EA 브라질' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '사모아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '오세아니아' SET p.category_id = c.id WHERE p.code = 'EA 사모아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '스웨덴' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 스웨덴' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '스위스' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 스위스' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '스페인' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 스페인' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '슬로바키아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 슬로바키아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '아르헨티나' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'EA 아르헨티나' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '아이슬란드' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 아이슬란드' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '아일랜드' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 아일랜드' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '영국' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 영국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '오스트리아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 오스트리아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 유럽34개국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '이스라엘' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'EA 이스라엘' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '이탈리아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 이탈리아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '체코' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 체코' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '칠레' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'EA 칠레' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '캐나다' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'EA 캐나다' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '케냐' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'EA 케냐' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '코소보' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 코소보' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '코스타리카' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'EA 코스타리카' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '콜롬비아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'EA 콜롬비아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '콩고민주공화국' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'EA 콩고민주공화국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '크로아티아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 크로아티아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '키프로스' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 키프로스' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '탄자니아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'EA 탄자니아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '튀르키예' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 튀르키예' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '페루' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'EA 페루' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '포르투갈' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 포르투갈' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '폴란드' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 폴란드' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '프랑스' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 프랑스' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '핀란드' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 핀란드' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '헝가리' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'EA 헝가리' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'TG 남미6개국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'TG 남미8개국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '남아공' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'TG 남아공' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '대한민국' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TG 대한민국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'TG 미국&캐나다' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'TG 미국&캐나다&맥시코' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TG 싱말태' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'TG 아프리카전체' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'TG 유럽33개국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '일본' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TG 일본' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '파나마' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'TG 파나마' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS MEA4' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '뉴질랜드' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '오세아니아' SET p.category_id = c.id WHERE p.code = 'TS 뉴질랜드' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'TS 동유럽6개국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '동티모르' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 동티모르' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '라오스' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 라오스' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '말레이시아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 말레이시아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '멕시코' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'TS 멕시코' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '모로코' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'TS 모로코' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '모리셔스' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'TS 모리셔스' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '몰디브' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 몰디브' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '몽골' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 몽골' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '미국' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'TS 미국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '바레인' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'TS 바레인' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'TS 발칸반도12개국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '베트남' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 베트남' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '사우디아라비아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'TS 사우디아라비아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'TS 서유럽&중유럽베스트셀러' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '싱가포르' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 싱가포르' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 싱말태인베' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '아랍에미리트' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'TS 아랍에미리트' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '아루바' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'TS 아루바' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'TS 아메리카33개국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '요르단' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'TS 요르단' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '이집트' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'TS 이집트' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '인도' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 인도' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '인도네시아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 인도네시아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '미주' SET p.category_id = c.id WHERE p.code = 'TS 중남미20개국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '카타르' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'TS 카타르' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'TS 코카서스3개국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '태국' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 태국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '피지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '오세아니아' SET p.category_id = c.id WHERE p.code = 'TS 피지' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '피지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '오세아니아' SET p.category_id = c.id WHERE p.code = 'TS 피지-end' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '필리핀' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 필리핀' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '호주' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '오세아니아' SET p.category_id = c.id WHERE p.code = 'TS 호주' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '홍콩' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'TS 홍콩' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '괌·사이판' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '오세아니아' SET p.category_id = c.id WHERE p.code = 'WO 괌&사이판' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '오세아니아' SET p.category_id = c.id WHERE p.code = 'WO 뉴질랜드&호주' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '대만' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'WO 대만' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'WO 덴마크&스웨덴' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '방글라데시' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'WO 방글라데시' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '스리랑카' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'WO 스리랑카' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'WO 싱말' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'WO 아프리카6개국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'WO 영국&아일랜드' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '오만' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '중동·아프리카' SET p.category_id = c.id WHERE p.code = 'WO 오만' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'WO 유럽7개국&이스라엘' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'WO 이탈리아&오스트리아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '일본' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'WO 일본 SOFTBANK' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '중국' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'WO 중국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'WO 중홍마' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '캄보디아' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'WO 캄보디아' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '유럽' SET p.category_id = c.id WHERE p.code = 'WO 프랑스&영국' AND p.category_id IS NULL;
UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = '패키지' JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = '아시아' SET p.category_id = c.id WHERE p.code = 'WO 홍마' AND p.category_id IS NULL;

-- 확인: 카테고리 없는 상품 (관리자 화면에서 지정)
SELECT code FROM TB_CATALOG_PRODUCT WHERE category_id IS NULL ORDER BY code;
