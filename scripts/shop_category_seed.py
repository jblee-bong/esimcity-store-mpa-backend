# 자사몰 카테고리(지역 > 나라 / 패키지) 초기값 SQL 생성. CityFi 처럼 지역 아래 나라, 여러 나라 상품은 그 지역의 "패키지"
# 실행: python scripts/shop_category_seed.py > src/main/resources/sql/TB_SHOP_CATEGORY_SEED_20261201.sql
import io, sys

REGIONS = ['아시아', '유럽', '미주', '중동·아프리카', '오세아니아']
COUNTRIES = {
    '아시아': '대한민국 일본 중국 홍콩 대만 베트남 태국 싱가포르 말레이시아 인도네시아 필리핀 라오스 캄보디아 몽골 네팔 인도 방글라데시 스리랑카 몰디브 동티모르',
    '유럽': '영국 프랑스 독일 이탈리아 스페인 포르투갈 스위스 오스트리아 네덜란드 벨기에 그리스 튀르키예 체코 헝가리 폴란드 슬로바키아 크로아티아 루마니아 불가리아 '
            '몬테네그로 코소보 키프로스 아일랜드 아이슬란드 덴마크 스웨덴 노르웨이 핀란드 러시아',
    '미주': '미국 캐나다 멕시코 브라질 아르헨티나 칠레 페루 콜롬비아 코스타리카 도미니카공화국 파나마 아루바',
    '중동·아프리카': '아랍에미리트 사우디아라비아 카타르 바레인 오만 요르단 이스라엘 이집트 모로코 케냐 탄자니아 남아공 콩고민주공화국 모리셔스',
    '오세아니아': '호주 뉴질랜드 괌·사이판 피지 사모아',
}
POPULAR = '일본 베트남 태국 대만 홍콩 필리핀 중국 미국 괌·사이판'.split()
# 판매자코드의 나라 이름 표기 차이 → 카테고리 이름
ALIAS = {'맥시코': '멕시코', '괌&사이판': '괌·사이판', '일본 SOFTBANK': '일본', '피지-end': '피지'}
# 여러 나라 상품 → 지역 패키지
PACKAGES = {
    '아시아': '싱말 싱말태 싱말태인베 중홍마 홍마 MEA4',
    '유럽': '유럽34개국 유럽33개국 동유럽6개국 발칸반도12개국 서유럽&중유럽베스트셀러 덴마크&스웨덴 영국&아일랜드 유럽7개국&이스라엘 '
            '이탈리아&오스트리아 프랑스&영국 코카서스3개국',
    '미주': '남미6개국 남미8개국 미국&캐나다 미국&캐나다&맥시코 아메리카33개국 중남미20개국',
    '중동·아프리카': '아프리카6개국 아프리카전체',
    '오세아니아': '뉴질랜드&호주',
}
# 판매자코드 (국가별로고정리 폴더 + 스펙 없는 상품)
CODES = '''EA 그리스|EA 네덜란드|EA 네팔|EA 노르웨이|EA 덴마크|EA 도미니카공화국|EA 독일|EA 루마니아|EA 몬테네그로|EA 벨기에|EA 불가리아|EA 브라질|EA 사모아|EA 스웨덴|EA 스위스|EA 스페인|EA 슬로바키아|EA 아르헨티나|EA 아이슬란드|EA 아일랜드|EA 영국|EA 오스트리아|EA 유럽34개국|EA 이스라엘|EA 이탈리아|EA 체코|EA 칠레|EA 캐나다|EA 케냐|EA 코소보|EA 코스타리카|EA 콜롬비아|EA 콩고민주공화국|EA 크로아티아|EA 키프로스|EA 탄자니아|EA 튀르키예|EA 페루|EA 포르투갈|EA 폴란드|EA 프랑스|EA 핀란드|EA 헝가리|EA 러시아|TG 남미6개국|TG 남미8개국|TG 남아공|TG 대한민국|TG 미국&캐나다|TG 미국&캐나다&맥시코|TG 싱말태|TG 일본|TG 파나마|TG 유럽33개국|TG 아프리카전체|TS MEA4|TS 뉴질랜드|TS 동유럽6개국|TS 동티모르|TS 라오스|TS 말레이시아|TS 멕시코|TS 모로코|TS 모리셔스|TS 몰디브|TS 몽골|TS 미국|TS 바레인|TS 발칸반도12개국|TS 베트남|TS 사우디아라비아|TS 서유럽&중유럽베스트셀러|TS 싱가포르|TS 싱말태인베|TS 아랍에미리트|TS 아루바|TS 아메리카33개국|TS 요르단|TS 이집트|TS 인도|TS 인도네시아|TS 중남미20개국|TS 카타르|TS 코카서스3개국|TS 태국|TS 피지|TS 피지-end|TS 필리핀|TS 호주|TS 홍콩|WO 괌&사이판|WO 뉴질랜드&호주|WO 대만|WO 덴마크&스웨덴|WO 방글라데시|WO 스리랑카|WO 싱말|WO 아프리카6개국|WO 영국&아일랜드|WO 오만|WO 유럽7개국&이스라엘|WO 이탈리아&오스트리아|WO 일본 SOFTBANK|WO 중국|WO 중홍마|WO 캄보디아|WO 프랑스&영국|WO 홍마'''.split('|')

country_region = {c: r for r, cs in COUNTRIES.items() for c in cs.split()}
package_region = {p: r for r, ps in PACKAGES.items() for p in ps.split()}


def target(code):
    """판매자코드 → (지역, 카테고리 이름) 또는 None"""
    name = code.split(' ', 1)[1] if ' ' in code else code
    name = ALIAS.get(name, name)
    if name in country_region:
        return country_region[name], name
    if name in package_region:
        return package_region[name], '패키지'
    return None


def q(s):
    return "'" + s.replace("'", "''") + "'"


mapping = {c: target(c) for c in CODES}
missing = [c for c, t in mapping.items() if t is None]
assert not missing, missing
used = {t for t in mapping.values()}

out = io.StringIO()
w = out.write
w('-- 자사몰 카테고리: 지역 > 나라 (여러 나라 상품은 지역 아래 "패키지"). 생성: scripts/shop_category_seed.py\n')
w('-- 1회 실행. 카테고리는 상품이 있는 나라만 만듦. 새 나라·수정은 관리자 자사몰 상품 화면에서\n\n')
w('''CREATE TABLE IF NOT EXISTS TB_SHOP_CATEGORY (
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

''')
w('-- 지역\n')
for i, r in enumerate(REGIONS, 1):
    w('INSERT INTO TB_SHOP_CATEGORY (parent_id, name, sort) SELECT NULL, %s, %d FROM DUAL WHERE NOT EXISTS (SELECT 1 FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = %s);\n' % (q(r), i, q(r)))
w('\n-- 나라·패키지 (지역 안에서 이름순, 패키지는 맨 뒤)\n')
for r in REGIONS:
    names = sorted(n for (rr, n) in used if rr == r and n != '패키지')
    if (r, '패키지') in used:
        names.append('패키지')
    for i, n in enumerate(names, 1):
        w('INSERT IGNORE INTO TB_SHOP_CATEGORY (parent_id, name, sort, popular_yn) SELECT id, %s, %d, %s FROM TB_SHOP_CATEGORY WHERE parent_id IS NULL AND name = %s;\n'
          % (q(n), 999 if n == '패키지' else i, q('Y' if n in POPULAR else 'N'), q(r)))
w('\n-- 상품 → 카테고리 (이미 정한 상품은 그대로)\n')
for code, (r, n) in sorted(mapping.items()):
    w('UPDATE TB_CATALOG_PRODUCT p JOIN TB_SHOP_CATEGORY c ON c.name = %s JOIN TB_SHOP_CATEGORY pr ON pr.id = c.parent_id AND pr.name = %s '
      'SET p.category_id = c.id WHERE p.code = %s AND p.category_id IS NULL;\n' % (q(n), q(r), q(code)))
w('''
-- 확인: 카테고리 없는 상품 (관리자 화면에서 지정)
SELECT code FROM TB_CATALOG_PRODUCT WHERE category_id IS NULL ORDER BY code;
''')
sys.stdout.reconfigure(encoding='utf-8')
sys.stdout.write(out.getvalue())
