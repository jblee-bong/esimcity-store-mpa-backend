# 국가별로고정리/{판매자상품코드}/*.html → TB_ESIM_SPEC INSERT SQL (데일리/무제한/총량제 섹션별 12항목)
# 사용: python -I spec_import.py <국가별로고정리 경로> <out.sql> <report.txt>
import os, re, sys, html as H

ROOT, OUT_SQL, OUT_REP = sys.argv[1:4]
FIELDS = [  # (라벨, 컬럼)
    ('통신사', 'carrier'), ('네트워크', 'network'), ('사용 일수 차감', 'day_count'), ('데이터 리셋', 'data_reset'),
    ('충전', 'topup'), ('데이터 소진 시', 'after_quota'), ('한국/현지 등록', 'install_where'),
    ('사용 기한', 'valid_period'), ('현지 번호', 'local_number'), ('통화 / 문자', 'call_sms'),
    ('핫스팟 / 테더링', 'hotspot'), ('사용량 조회', 'usage_check')]


def text(s):
    s = re.sub(r'<!--.*?-->', ' ', s, flags=re.S)
    s = re.sub(r'<[^>]+>', ' ', s)
    return re.sub(r'\s+', ' ', H.unescape(s)).strip()


def parse(s):
    s = s.split('PLAN GUIDE')[0]
    if '<!--' not in s:  # 스마트스토어 편집기에서 다시 내보낸 HTML 은 주석이 빠짐 → 헤더(h2)·라벨 앞에 경계 주석 복원
        s = re.sub(r'(<h2[^>]*>\s*(데일리|무제한|총량제))', r'<!-- (\2) -->\1', s)
        for label, _ in FIELDS:
            s = re.sub(r'(<span[^>]*>\s*' + re.escape(label) + r'\s*</span>)', r'<!-- -->\1', s)
    # 섹션 경계: "(데일리)" / "(무제한)" / "(총량제)" 헤더 주석
    marks = [(m.start(), m.group(1)) for m in re.finditer(r'<!--[^>]*\((데일리|무제한|총량제)\)[^>]*-->', s)]
    secs = []
    for i, (pos, typ) in enumerate(marks):
        body = s[pos: marks[i + 1][0] if i + 1 < len(marks) else len(s)]
        row = {'plan_type': {'데일리': 'DAILY', '무제한': 'UNLIMITED', '총량제': 'TOTAL'}[typ]}
        # 제목(나라명)·커버리지: 타입 글자 다음, 첫 라벨 전까지
        head = text(re.sub(r'<!--.*?-->', ' ', body, flags=re.S).split('통신사')[0])
        head = head.split(typ, 1)[1].strip() if typ in head else head
        parts = [p.strip() for p in head.split('✓')]
        row['title'] = re.sub(r'^\(.*?\)\s*', '', parts[0])  # 무제한: '(평균 5Mbps 속도) 아루바' → '아루바'
        row['coverage'] = parts[1] if len(parts) > 1 else ''
        for label, col in FIELDS:
            m = re.search(r'<span[^>]*>\s*' + re.escape(label) + r'\s*</span>(.*?)(?=<!--|$)', body, flags=re.S)
            v = text(m.group(1)) if m else ''
            row[col] = v.replace('✓ ', '').replace('✓', '').strip()
        secs.append(row)
    return secs


def q(v):
    if v == '':
        return 'NULL'
    return "'" + v.replace('\\', '\\\\').replace("'", "''") + "'"


sql, rep, seen = [], [], set()
for d in sorted(os.listdir(ROOT)):
    p = os.path.join(ROOT, d)
    if not os.path.isdir(p):
        continue
    htmls = sorted(f for f in os.listdir(p) if f.endswith('.html'))
    if not htmls:
        rep.append('HTML 없음: ' + d)
        continue
    htmls.sort(key=lambda f: os.path.getmtime(os.path.join(p, f)), reverse=True)  # 최신 파일 우선
    read = lambda f: parse(open(os.path.join(p, f), encoding='utf-8', errors='replace').read())
    secs = read(htmls[0])
    if len(htmls) > 1:
        same = all(read(f) == secs for f in htmls[1:])
        rep.append('HTML 여러 개 (%s 사용, 내용 %s): %s %s' % (htmls[0], '같음' if same else '다름', d, htmls))
    if not secs:
        rep.append('파싱 실패: ' + d)
        continue
    for r in secs:
        if (d, r['plan_type']) in seen:
            rep.append('섹션 중복(건너뜀): %s %s' % (d, r['plan_type']))
            continue
        seen.add((d, r['plan_type']))
        empty = [c for _, c in FIELDS if not r[c] and not (c == 'data_reset' and r['plan_type'] != 'DAILY') and not (c == 'topup' and r['plan_type'] == 'UNLIMITED')]
        if empty:
            rep.append('빈 항목: %s %s %s' % (d, r['plan_type'], empty))
        cols = ['seller_code', 'plan_type', 'title'] + [c for _, c in FIELDS]
        vals = [d, r['plan_type'], r['title']] + [r[c] for _, c in FIELDS]
        sql.append('INSERT INTO TB_ESIM_SPEC (%s) VALUES (%s);' % (', '.join(cols), ', '.join(q(v) for v in vals)))

assert sql, 'no rows'
hdr = ('-- 국가별로고정리 HTML → TB_ESIM_SPEC (생성: spec_import.py). 다시 돌려도 되게 지우고 넣음\n'
       'DELETE FROM TB_ESIM_SPEC;\n')
open(OUT_SQL, 'w', encoding='utf-8').write(hdr + '\n'.join(sql) + '\n')
open(OUT_REP, 'w', encoding='utf-8').write('rows %d\n' % len(sql) + '\n'.join(rep) + '\n')
print('rows', len(sql), 'issues', len(rep))
