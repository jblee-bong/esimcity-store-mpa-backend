package com.naver.naverspabackend.service.wifi.impl;

import com.google.gson.Gson;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.EncodeHintType;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.qrcode.QRCodeWriter;
import com.naver.naverspabackend.dto.CodeDto;
import com.naver.naverspabackend.dto.WifiCategoryDto;
import com.naver.naverspabackend.dto.WifiDeviceDto;
import com.naver.naverspabackend.dto.WifiMemberDto;
import com.naver.naverspabackend.dto.WifiOrderDto;
import com.naver.naverspabackend.dto.WifiPointLogDto;
import com.naver.naverspabackend.dto.WifiProductDto;
import com.naver.naverspabackend.exception.WifiException;
import com.naver.naverspabackend.mybatis.mapper.CodeMapper;
import com.naver.naverspabackend.mybatis.mapper.WifiMapper;
import com.naver.naverspabackend.service.payup.PayUpService;
import com.naver.naverspabackend.service.wifi.WifiAdminService;
import com.naver.naverspabackend.service.wifi.WifiAuthService;
import com.naver.naverspabackend.service.wifi.WifiAutoCharge;
import com.naver.naverspabackend.service.wifi.WifiPricing;
import com.naver.naverspabackend.service.wifi.WifiService;
import com.naver.naverspabackend.service.wifi.WifiSmsSender;
import com.naver.naverspabackend.util.TugeDeviceUtil;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.math.BigDecimal;
import java.security.SecureRandom;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.Base64;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class WifiAdminServiceImpl implements WifiAdminService {

    private static final double DEFAULT_RATE = 1450;

    @Autowired
    private WifiMapper wifiMapper;
    @Autowired
    private CodeMapper codeMapper;
    @Autowired
    private TugeDeviceUtil tuge;
    @Autowired
    private WifiPricing pricing;
    @Autowired
    private WifiService wifiService;
    @Autowired
    private org.springframework.data.redis.core.RedisTemplate<String, Object> redisTemplate;
    @Autowired
    private PayUpService payUpService;
    @Autowired
    private WifiSmsSender smsSender;
    @Autowired
    private WifiAutoCharge autoCharge;

    /** 페이업 수수료 1.8% + 부가세 = 1.98% (OrderController·ShopAdminController 와 같은 값) */
    @Value("${payup.feeRate:0.0198}")
    private double feeRate;
    @Value("${wifi.pointValidDays:365}")
    private int pointValidDays;
    @Value("${wifi.appUrl:https://www.esimcity.co.kr/wifi}")
    private String appUrl;

    private final Gson gson = new Gson();

    /* ===================== MCC 나라 표 ===================== */

    /** 서버 시작 시 DB 표로 교체. 테이블이 없거나(SQL 미적용) 비었으면 TSV 기본값 그대로 */
    @javax.annotation.PostConstruct
    public void loadMccTable() {
        try {
            reloadMcc();
        } catch (Exception e) {
            log.warn("[WIFI] MCC 표 DB 읽기 실패, 기본 TSV 사용: {}", e.getMessage());
        }
    }

    private void reloadMcc() {
        List<String[]> rows = new ArrayList<>();
        for (Map<String, Object> m : wifiMapper.mccList()) {
            rows.add(new String[] {String.valueOf(m.get("mcc")), String.valueOf(m.get("iso")), String.valueOf(m.get("name"))});
        }
        com.naver.naverspabackend.service.wifi.WifiCountries.reload(rows);
    }

    @Override
    public List<Map<String, Object>> mccList() {
        return wifiMapper.mccList();
    }

    @Override
    @Transactional
    public void saveMcc(Map<String, Object> param) {
        Object rawId = param.get("id");
        Long id = rawId == null || rawId.toString().isEmpty() ? null : Long.valueOf(rawId.toString());
        String mcc = param.get("mcc") == null ? "" : param.get("mcc").toString().trim();
        String iso = param.get("iso") == null ? "" : param.get("iso").toString().trim().toUpperCase();
        String name = param.get("name") == null ? "" : param.get("name").toString().trim();
        if (!mcc.matches("\\d{3}|-")) throw new WifiException("MCC 는 숫자 3자리로 입력해주세요. (MCC 없이 나라만 넣을 때는 -)");
        if (!iso.matches("[A-Z]{2}")) throw new WifiException("ISO 는 영문 2글자로 입력해주세요. (예: JP)");
        if (name.isEmpty() || name.length() > 50) throw new WifiException("나라 이름을 입력해주세요.");
        if (wifiMapper.countMccDup(id, mcc, iso) > 0) throw new WifiException("이미 있는 MCC 입니다. 기존 줄을 수정해주세요.");
        if (id == null) wifiMapper.insertMcc(mcc, iso, name);
        else wifiMapper.updateMcc(id, mcc, iso, name);
        wifiMapper.renameIso(iso, name);
        reloadMcc();
    }

    @Override
    @Transactional
    public void deleteMcc(Long id) {
        wifiMapper.deleteMcc(id);
        reloadMcc();
    }

    @Override
    public double exchangeRate() {
        Map<String, Object> q = new HashMap<>();
        q.put("codeGroup", "WIFI");
        q.put("codeCd", "RATE");
        CodeDto c = codeMapper.fetch(q);
        try {
            return c == null ? DEFAULT_RATE : Double.parseDouble(c.getCodeValue());
        } catch (Exception e) {
            return DEFAULT_RATE;
        }
    }

    /* ===================== 상품 ===================== */

    @Override
    public Map<String, Object> productList(Map<String, Object> param) {
        paging(param);
        List<WifiProductDto> list = wifiMapper.adminProductList(param);
        Map<Long, WifiCategoryDto> cats = pricing.categories();
        for (WifiProductDto p : list) {
            pricing.fillUnitPrice(p, cats); // 나라 정책으로 계산한 1일(고정) 판매가
            p.setCountries(com.naver.naverspabackend.service.wifi.WifiCountries.of(p.getMcc(), p.getCountryOverride(), p.getCountryCodeList()));
            p.setUnknownMcc(com.naver.naverspabackend.service.wifi.WifiCountries.unknown(p.getMcc(), p.getCountryCodeList()));
        }
        Map<String, Object> r = new HashMap<>();
        r.put("list", list);
        r.put("total", wifiMapper.adminProductCount(param));
        r.put("rate", exchangeRate());
        // 전체 상품에서 MCC 표에 없는 번호 → 그 번호를 쓰는 상품들 (화면 위 경고)
        Map<String, List<String>> unknown = new java.util.TreeMap<>();
        for (WifiProductDto p : wifiMapper.activeProductMcc()) {
            for (String code : com.naver.naverspabackend.service.wifi.WifiCountries.unknown(p.getMcc(), p.getCountryCodeList())) {
                unknown.computeIfAbsent(code, k -> new ArrayList<>()).add(p.getDisplayName() != null ? p.getDisplayName() : p.getProductCode());
            }
        }
        r.put("unknownMcc", unknown);
        return r;
    }

    @Override
    public Map<String, Object> syncProducts() {
        if (!tuge.isConfigured()) throw new WifiException("TUGE 디바이스 API 설정(api.tugeDevice)이 없습니다.");
        List<String> codes = new ArrayList<>();
        int page = 1;
        int total = Integer.MAX_VALUE;
        int seen = 0;
        while (seen < total && page <= 100) {
            Map<String, Object> res = tuge.getProductList(page, 100);
            if (!TugeDeviceUtil.isOk(res)) {
                throw new WifiException("TUGE 상품 조회 실패 (" + res.get("code") + " " + res.get("msg") + "). 기존 상품은 그대로입니다.");
            }
            if (res.get("total") instanceof Number) total = ((Number) res.get("total")).intValue();
            if (!(res.get("data") instanceof Collection) || ((Collection<?>) res.get("data")).isEmpty()) break;
            for (Object o : (Collection<?>) res.get("data")) {
                if (!(o instanceof Map)) continue;
                seen++;
                WifiProductDto p = fromTuge((Map<?, ?>) o);
                if (p.getProductCode() == null) continue;
                wifiMapper.upsertProductFromTuge(p);
                codes.add(p.getProductCode());
            }
            page++;
        }
        int inactive = codes.isEmpty() ? 0 : wifiMapper.markMissingProductsInactive(codes);
        Map<String, Object> r = new HashMap<>();
        r.put("synced", codes.size());
        r.put("inactive", inactive);
        log.info("[WIFI] 상품 동기화 synced={} inactive={}", codes.size(), inactive);
        return r;
    }

    private WifiProductDto fromTuge(Map<?, ?> m) {
        WifiProductDto p = new WifiProductDto();
        p.setProductCode(str(m.get("productCode")));
        p.setTugeName(str(m.get("productName")));
        p.setProductType(str(m.get("productType")));
        p.setDays(intOrNull(m.get("days")));
        p.setValidityPeriod(intOrNull(m.get("validityPeriod")));
        p.setDataLimited(str(m.get("dataLimited")));
        Integer dataTotal = intOrNull(m.get("dataTotal"));
        p.setDataTotal(dataTotal == null ? str(m.get("dataTotal")) : String.valueOf(dataTotal));
        p.setDataUnit(str(m.get("dataUnit")));
        p.setMcc(str(m.get("mcc"))); // TEXT 칸이라 자르지 않음 (잘리면 나라 판별이 틀어짐)
        p.setDeviceType(str(m.get("deviceType")));
        p.setSettlementUsd(m.get("settlementPrice") == null ? null : new BigDecimal(m.get("settlementPrice").toString()));
        Object popup = m.get("popupList") != null ? m.get("popupList") : m.get("refuelingPackage"); // 문서는 popupList, 실제 응답은 refuelingPackage
        p.setPopupJson(popup == null ? null : gson.toJson(popup));
        p.setActiveType(str(m.get("activeType")));
        p.setRuleDesc(str(m.get("ruleDesc")));
        p.setTugeModifiedDt(str(m.get("lastModifiedTime")));
        // 운영 응답에만 있는 필드 (문서 V1.23 에 없음) + 원본 전체
        p.setHighSpeed(str(m.get("highSpeed")));
        p.setLimitSpeed(str(m.get("limitSpeed")));
        p.setShowGradeNumber(str(m.get("showGradeNumber")));
        p.setCountryCodeList(str(m.get("countryCodeList")));
        p.setPeriodType(str(m.get("periodType")));
        p.setIsContract(str(m.get("isContract")));
        p.setMinOrderCycle(intOrNull(m.get("minOrderCycle")));
        p.setFirstOrderPrice(m.get("firstOrderPrice") == null ? null : new BigDecimal(m.get("firstOrderPrice").toString()));
        p.setRawJson(new com.google.gson.GsonBuilder().serializeNulls().create().toJson(m)); // null 필드도 남김
        // 데일리는 dataTotal 이 "unlimited" 로 와서 하루 고속 용량을 규칙/이름에서 읽음 (관리자가 넣은 값이 있으면 SQL 에서 그 값 유지)
        // 운영 응답엔 ruleDesc 가 없고 highSpeed("2048(M)") 가 옴 → 그걸 먼저, 없으면 이름에서 추측
        if ("DAILY".equals(p.getProductType())) {
            Integer hs = highSpeedMb(str(m.get("highSpeed")));
            p.setDailyHighSpeedMb(hs != null ? hs : dailyMbOf(p.getRuleDesc(), p.getTugeName()));
        }
        return p;
    }

    // "5G 망" 같은 통신 세대는 용량으로 읽지 않게, G/M 단독은 코드 형식(1G(ZD))만
    private static final java.util.regex.Pattern DATA_SIZE = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*(GB|MB|G(?=[(/\\-]|$)|M(?=[(/\\-]|$))", java.util.regex.Pattern.CASE_INSENSITIVE);

    /** TUGE highSpeed "2048(M)" / "2(G)" / "500(K)" → MB. 못 읽으면 null */
    static Integer highSpeedMb(String v) {
        if (v == null) return null;
        java.util.regex.Matcher m = java.util.regex.Pattern.compile("(\\d+(?:\\.\\d+)?)\\s*\\(([GMK])\\)", java.util.regex.Pattern.CASE_INSENSITIVE).matcher(v);
        if (!m.find()) return null;
        double n = Double.parseDouble(m.group(1));
        String u = m.group(2).toUpperCase();
        int mb = (int) Math.round(u.equals("G") ? n * 1024 : u.equals("K") ? n / 1024 : n);
        return mb > 0 ? mb : null;
    }

    /** "1GB of high-speed data per day" / "D-003-S-D-1G(ZD)" → 1024. 못 찾으면 null */
    static Integer dailyMbOf(String... texts) {
        for (String t : texts) {
            if (t == null) continue;
            java.util.regex.Matcher m = DATA_SIZE.matcher(t);
            if (m.find()) {
                double v = Double.parseDouble(m.group(1));
                return (int) Math.round(m.group(2).toUpperCase().startsWith("G") ? v * 1024 : v);
            }
        }
        return null;
    }

    @Override
    public WifiProductDto productDetail(String productCode) {
        WifiProductDto p = wifiMapper.findProduct(productCode);
        if (p == null) throw new WifiException("상품이 없습니다.");
        pricing.fillPrices(p); // 화면에서 1일/7일/30일 예시 가격 표시
        p.setCountries(com.naver.naverspabackend.service.wifi.WifiCountries.of(p.getMcc(), p.getCountryOverride(), p.getCountryCodeList()));
        return p;
    }

    @Override
    @Transactional
    public void updateProduct(WifiProductDto dto) {
        WifiProductDto p = wifiMapper.findProduct(dto.getProductCode());
        if (p == null) throw new WifiException("상품이 없습니다.");

        // 기간: 1일 데일리/1개월 월간만 고객이 일(월)수 선택, 나머지는 1 고정 (TUGE 3.4 orderPeriod 규칙)
        if (p.isPeriodSelectable()) {
            if (dto.getMinPeriod() < 1 || dto.getMaxPeriod() < dto.getMinPeriod() || dto.getMaxPeriod() > 365) {
                throw new WifiException("최소/최대 기간을 확인해주세요 (1 ≤ 최소 ≤ 최대 ≤ 365).");
            }
        } else {
            dto.setMinPeriod(1);
            dto.setMaxPeriod(1);
        }
        if (dto.getCategoryId() != null && wifiMapper.findCategory(dto.getCategoryId()) == null) throw new WifiException("나라를 다시 선택해주세요.");

        if ("Y".equals(dto.getSaleYn())) {
            if (!"Y".equals(p.getTugeActive())) throw new WifiException("TUGE 에서 판매중지된 상품은 판매할 수 없습니다.");
            if (StringUtils.isBlank(dto.getDisplayName())) throw new WifiException("표시명을 입력해주세요.");
            if (dto.getCategoryId() == null) throw new WifiException("나라를 선택해주세요. (판매가는 나라 가격정책으로 계산됩니다)");
            if (p.getSettlementUsd() == null) throw new WifiException("TUGE 원가가 없는 상품은 판매할 수 없습니다.");
        }
        dto.setSaleYn("Y".equals(dto.getSaleYn()) ? "Y" : "N");
        dto.setCountryOverride(com.naver.naverspabackend.service.wifi.WifiCountries.normalizeOverride(dto.getCountryOverride()));
        dto.setAfterUse("SLOW".equals(dto.getAfterUse()) || "STOP".equals(dto.getAfterUse()) ? dto.getAfterUse() : null);
        wifiMapper.updateProductSale(dto);
    }

    /* ===================== 카테고리 ===================== */

    @Override
    public List<WifiCategoryDto> categoryList() {
        return wifiMapper.adminCategoryList();
    }

    @Override
    public WifiCategoryDto saveCategory(WifiCategoryDto dto) {
        if (StringUtils.isBlank(dto.getName())) throw new WifiException("카테고리명을 입력해주세요.");
        if (StringUtils.isBlank(dto.getUseYn())) dto.setUseYn("Y");
        if (dto.getUsdRate() != null && dto.getUsdRate() <= 0) dto.setUsdRate(null);
        for (Double m : new Double[] {dto.getMarginRate(), dto.getTotalMarginRate()}) {
            if (m != null && (m < 0 || m > 500)) throw new WifiException("마진율은 0~500% 사이로 입력해주세요.");
        }
        if (StringUtils.isNotBlank(dto.getPeriodRules())) {
            // 화면에서 [{from, rate}] JSON 으로 보냄 → 정리해서 다시 저장 (잘못된 행 제거, 일수 순 정렬)
            java.util.TreeMap<Integer, Double> rules = WifiPricing.parseRules(dto.getPeriodRules());
            List<Map<String, Object>> clean = new ArrayList<>();
            for (Map.Entry<Integer, Double> e : rules.entrySet()) {
                Map<String, Object> m = new java.util.LinkedHashMap<>();
                m.put("from", e.getKey());
                m.put("rate", e.getValue());
                clean.add(m);
            }
            dto.setPeriodRules(clean.isEmpty() ? null : gson.toJson(clean));
        }
        // 2단계까지만: 상위는 지역(상위가 없는 카테고리)이어야 하고, 하위가 있는 지역은 나라로 바꿀 수 없음
        if (dto.getParentId() != null) {
            WifiCategoryDto parent = wifiMapper.findCategory(dto.getParentId());
            if (parent == null || parent.getParentId() != null || parent.getId().equals(dto.getId())) {
                throw new WifiException("상위 카테고리는 지역(1단계)만 선택할 수 있습니다.");
            }
            if (dto.getId() != null && wifiMapper.countChildCategories(dto.getId()) > 0) {
                throw new WifiException("하위 나라가 있는 지역은 다른 지역 아래로 옮길 수 없습니다.");
            }
        }
        if (dto.getId() == null) wifiMapper.insertCategory(dto);
        else wifiMapper.updateCategory(dto);
        return dto;
    }

    @Override
    @Transactional
    public void deleteCategory(Long id) {
        if (wifiMapper.countChildCategories(id) > 0) throw new WifiException("하위 나라를 먼저 삭제하거나 다른 지역으로 옮겨주세요.");
        wifiMapper.deleteCategoryMappings(id);
        wifiMapper.deleteCategory(id);
    }

    /* ===================== 장비 ===================== */

    @Override
    public Map<String, Object> deviceList(Map<String, Object> param) {
        paging(param);
        List<WifiDeviceDto> list = wifiMapper.adminDeviceList(param);
        for (WifiDeviceDto d : list) d.setQrUrl(appUrl + "/?d=" + d.getSn()); // "/wifi/?d=" (슬래시 포함)
        Map<String, Object> r = new HashMap<>();
        r.put("list", list);
        r.put("total", wifiMapper.adminDeviceCount(param));
        return r;
    }

    @Override
    public Map<String, Object> syncDevices() {
        if (!tuge.isConfigured()) throw new WifiException("TUGE 디바이스 API 설정(api.tugeDevice)이 없습니다.");
        int count = 0;
        int page = 1;
        int total = Integer.MAX_VALUE;
        while (count < total && page <= 200) {
            Map<String, Object> res = tuge.getDeviceList(page, 100);
            if (!TugeDeviceUtil.isOk(res)) throw new WifiException("TUGE 장비 조회 실패 (" + res.get("code") + ")");
            if (res.get("total") instanceof Number) total = ((Number) res.get("total")).intValue();
            if (!(res.get("data") instanceof Collection) || ((Collection<?>) res.get("data")).isEmpty()) break;
            for (Object o : (Collection<?>) res.get("data")) {
                if (!(o instanceof Map)) continue;
                Map<?, ?> m = (Map<?, ?>) o;
                String sn = str(m.get("deviceNO"));
                if (sn == null) continue;
                wifiMapper.upsertDevice(sn.trim().toUpperCase(), str(m.get("deviceType")), str(m.get("deviceStatus")));
                count++;
            }
            page++;
        }
        Map<String, Object> r = new HashMap<>();
        r.put("synced", count);
        return r;
    }

    @Override
    public void releaseDevice(String sn, String adminId) {
        WifiDeviceDto d = wifiMapper.findDevice(sn);
        if (d == null || d.getMemberId() == null) throw new WifiException("등록된 장비가 아닙니다.");
        autoCharge.cancelForDevice(sn, null);
        wifiMapper.releaseDevice(sn, null);
        wifiMapper.insertDeviceLog(sn, d.getMemberId(), "ADMIN_RELEASE", adminId);
    }

    /* ===================== 회원 / 포인트 ===================== */

    @Override
    public Map<String, Object> memberList(Map<String, Object> param) {
        paging(param);
        Map<String, Object> r = new HashMap<>();
        r.put("list", wifiMapper.adminMemberList(param));
        r.put("total", wifiMapper.adminMemberCount(param));
        return r;
    }

    @Override
    public List<WifiPointLogDto> pointLogs(Long memberId) {
        return wifiMapper.pointLogList(memberId);
    }

    @Override
    @Transactional
    public void adjustPoint(Long memberId, int amount, String memo, String adminId, boolean notify) {
        WifiMemberDto m = wifiMapper.findMemberById(memberId);
        if (m == null || "DELETED".equals(m.getStatus())) throw new WifiException("회원이 없습니다.");
        if (amount == 0) throw new WifiException("금액을 입력해주세요.");
        if (amount < 0) {
            if (wifiMapper.usePoint(memberId, -amount) == 0) throw new WifiException("차감할 포인트가 잔액보다 많습니다.");
        } else {
            wifiMapper.addPoint(memberId, amount);
            wifiMapper.extendPointExpire(memberId, expireDate());
        }
        log(memberId, amount, "ADMIN", adminId, memo);
        if (notify) notifyPoint(m.getTel(), memberId, amount, memo);
    }

    /** 관리자 지급·차감 알림톡 (사유 = 관리자가 쓴 메모가 그대로 나감) */
    private void notifyPoint(String tel, Long memberId, int amount, String memo) {
        if (StringUtils.isBlank(tel)) return;
        WifiMemberDto now = wifiMapper.findMemberById(memberId);
        String amt = (amount > 0 ? "+" : "-") + WifiSmsSender.won(Math.abs(amount));
        String why = StringUtils.defaultIfBlank(memo, amount > 0 ? "포인트 지급" : "포인트 차감");
        String bal = WifiSmsSender.won(now == null ? 0 : now.getPointBalance());
        smsSender.talk(tel, WifiSmsSender.WF_POINT_ADJUST, WifiSmsSender.params("amount", amt, "memo", why, "balance", bal),
            "[이심시티] 포인트 " + amt + "P (" + why + "). 보유 " + bal + "P");
    }

    @Override
    @Transactional
    public Map<String, Object> grantPoints(List<Map<String, Object>> rows, String memo, String adminId, boolean notify) {
        int granted = 0;
        int created = 0;
        List<String> skipped = new ArrayList<>();
        for (Map<String, Object> row : rows) {
            String tel = WifiAuthService.normalizeTel(str(row.get("tel")));
            Integer point = intOrNull(row.get("point"));
            if (!tel.matches("01[016789][0-9]{7,8}") || point == null || point <= 0) {
                skipped.add(row.get("tel") + "/" + row.get("point"));
                continue;
            }
            WifiMemberDto m = wifiMapper.findMemberByTel(tel);
            if (m == null) {
                m = new WifiMemberDto();
                m.setTel(tel);
                m.setStatus("PRE");
                wifiMapper.insertMember(m);
                created++;
            }
            wifiMapper.addPoint(m.getId(), point);
            wifiMapper.extendPointExpire(m.getId(), expireDate());
            log(m.getId(), point, "GRANT", adminId, memo);
            if (notify) notifyPoint(tel, m.getId(), point, memo);
            granted++;
        }
        Map<String, Object> r = new HashMap<>();
        r.put("granted", granted);
        r.put("created", created);
        r.put("skipped", skipped);
        return r;
    }

    @Override
    public void expirePoints() {
        for (WifiMemberDto m : wifiMapper.selectExpiredPointMembers()) {
            log(m.getId(), -m.getPointBalance(), "EXPIRE", null, "유효기간 만료");
            wifiMapper.expirePoint(m.getId());
        }
    }

    // shortcut: 회원당 소멸일 하나 (추가 지급 시 늦은 날짜로 연장). 지급 건별 소멸이 필요하면 이력 기준 FIFO 로 바꿔야 함
    private java.util.Date expireDate() {
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DATE, pointValidDays);
        return c.getTime();
    }

    /* ===================== 쿠폰 ===================== */

    private final SecureRandom random = new SecureRandom();

    @Override
    @Transactional
    public String createCoupons(List<Map<String, Object>> items, String expireDt, String memo, String adminId) {
        LocalDate exp;
        try {
            exp = LocalDate.parse(StringUtils.trimToEmpty(expireDt));
        } catch (DateTimeParseException e) {
            throw new WifiException("등록 기한을 골라주세요.");
        }
        if (exp.isBefore(LocalDate.now(ZoneId.of("Asia/Seoul")))) throw new WifiException("등록 기한이 지난 날짜예요.");
        String batchNo = "CP" + LocalDate.now(ZoneId.of("Asia/Seoul")).toString().replace("-", "").substring(2) + String.format("%04d", random.nextInt(10000));
        List<Map<String, Object>> list = new ArrayList<>();
        for (Map<String, Object> item : items == null ? new ArrayList<Map<String, Object>>() : items) {
            Integer amount = intOrNull(item.get("amount"));
            Integer count = intOrNull(item.get("count"));
            if (amount == null || count == null || count == 0) continue;
            if (amount <= 0 || amount > 1_000_000) throw new WifiException("포인트를 확인해주세요: " + amount);
            if (count < 0) throw new WifiException("수량을 확인해주세요: " + count);
            for (int i = 0; i < count; i++) {
                Map<String, Object> c = new HashMap<>();
                c.put("code", newCouponCode());
                c.put("batchNo", batchNo);
                c.put("amount", amount);
                c.put("expireDt", exp.toString());
                c.put("memo", StringUtils.abbreviate(StringUtils.trimToNull(memo), 200));
                c.put("adminId", adminId);
                list.add(c);
            }
        }
        if (list.isEmpty()) throw new WifiException("만들 쿠폰 수량을 넣어주세요.");
        if (list.size() > 2000) throw new WifiException("한 번에 2000장까지 만들 수 있어요.");
        wifiMapper.insertCoupons(list); // 31^12 라 겹칠 일은 사실상 없음 (겹치면 unique 키로 실패 → 다시 만들기)
        return batchNo;
    }

    String newCouponCode() {
        StringBuilder b = new StringBuilder(12);
        for (int i = 0; i < 12; i++) b.append(WifiService.COUPON_CHARS.charAt(random.nextInt(WifiService.COUPON_CHARS.length())));
        return b.toString();
    }

    @Override
    public List<Map<String, Object>> couponBatches() {
        return wifiMapper.couponBatches();
    }

    @Override
    public List<Map<String, Object>> couponList(String batchNo) {
        List<Map<String, Object>> list = wifiMapper.couponList(batchNo);
        for (Map<String, Object> c : list) {
            String code = (String) c.get("code");
            c.put("display", code.substring(0, 4) + "-" + code.substring(4, 8) + "-" + code.substring(8));
            c.put("qr", qrDataUrl(appUrl + "/me?coupon=" + code));
        }
        return list;
    }

    @Override
    public int deleteUnusedCoupons(String batchNo) {
        if (StringUtils.isBlank(batchNo)) throw new WifiException("묶음을 골라주세요.");
        return wifiMapper.deleteUnusedCoupons(batchNo);
    }

    private static String qrDataUrl(String text) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Map<EncodeHintType, Object> hints = new HashMap<>();
            hints.put(EncodeHintType.MARGIN, 0);
            MatrixToImageWriter.writeToStream(new QRCodeWriter().encode(text, BarcodeFormat.QR_CODE, 240, 240, hints), "png", out);
            return "data:image/png;base64," + Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (WriterException | IOException e) {
            throw new WifiException("QR 만들기 실패: " + e.getMessage());
        }
    }

    private void log(Long memberId, int amount, String reason, String adminId, String memo) {
        WifiPointLogDto pl = new WifiPointLogDto();
        pl.setMemberId(memberId);
        pl.setAmount(amount);
        pl.setReason(reason);
        pl.setAdminId(adminId);
        pl.setMemo(StringUtils.abbreviate(memo, 500));
        wifiMapper.insertPointLog(pl);
    }

    /* ===================== 주문 ===================== */

    @Override
    public Map<String, Object> orderList(Map<String, Object> param) {
        paging(param);
        Map<String, Object> r = new HashMap<>();
        double rate = exchangeRate(); // 원가(원)를 저장하기 전 주문만 현재 환율로
        param.put("rate", rate);
        List<WifiOrderDto> list = wifiMapper.adminOrderList(param);
        for (WifiOrderDto o : list) {
            int[] p = profit(o.getPayKrw() - o.getRefundKrw(), costKrw(o, rate));
            o.setFeeKrw(p[0]);
            o.setSettleKrw(p[1]);
            o.setCostKrw(p[2]);
            o.setProfitKrw(p[3]);
        }
        r.put("list", list);
        r.put("total", wifiMapper.adminOrderCount(param));
        // 검색 조건 전체 합계 (결제 전·결제 실패 제외)
        Map<String, Object> s = wifiMapper.adminOrderSum(param);
        int[] p = profit(num(s, "netKrw"), num(s, "costKrw"));
        Map<String, Object> sum = new HashMap<>();
        sum.put("count", num(s, "cnt"));
        sum.put("netKrw", (int) num(s, "netKrw"));
        sum.put("pointKrw", (int) num(s, "pointKrw"));
        sum.put("feeKrw", p[0]);
        sum.put("settleKrw", p[1]);
        sum.put("costKrw", p[2]);
        sum.put("profitKrw", p[3]);
        r.put("sum", sum);
        r.put("feeRate", feeRate);
        r.put("rate", rate);
        return r;
    }

    /** 원가(원): 충전 완료 주문만. 전액 환불(REFUNDED)·TUGE 취소는 0 (TUGE 에 수동 취소해 비용 회수했다고 봄). 저장값 없으면 현재 환율 */
    static int costKrw(WifiOrderDto o, double rate) {
        if (!"DONE".equals(o.getTopupStatus()) || "REFUNDED".equals(o.getPaymentStatus()) || o.getTugeCancelDt() != null) return 0;
        if (o.getCostKrw() != null) return o.getCostKrw();
        return o.getSettlementUsd() == null ? 0 : (int) Math.round(o.getSettlementUsd().doubleValue() * rate);
    }

    /** [수수료, 정산가, 원가, 순익] (원). 순익은 현금 기준: 포인트로 낸 부분은 매출에 안 들어가고 원가만 잡힘 */
    int[] profit(double netKrw, double costKrw) {
        int fee = (int) Math.round(netKrw * feeRate);
        int settle = (int) netKrw - fee;
        int cost = (int) Math.round(costKrw);
        return new int[] {fee, settle, cost, settle - cost};
    }

    private static double num(Map<String, Object> m, String k) {
        Object v = m == null ? null : m.get(k);
        return v instanceof Number ? ((Number) v).doubleValue() : 0;
    }

    @Override
    public void retryOrder(String orderNo) {
        WifiOrderDto o = wifiMapper.findOrderByNo(orderNo);
        if (o == null) throw new WifiException("주문이 없습니다.");
        boolean paid = "PAID".equals(o.getPaymentStatus()) || "POINT_ONLY".equals(o.getPaymentStatus());
        if (!paid || !("RETRY".equals(o.getTopupStatus()) || "READY".equals(o.getTopupStatus()))) {
            throw new WifiException("결제 완료 + 충전 대기/재시도 상태인 주문만 재처리할 수 있습니다.");
        }
        o.setRetryCount(0);
        wifiService.fulfill(o);
    }

    @Override
    public void refundOrder(String orderNo, String adminId) {
        WifiOrderDto o = wifiMapper.findOrderByNo(orderNo);
        if (o == null) throw new WifiException("주문이 없습니다.");
        if ("REFUND_FAILED".equals(o.getPaymentStatus())) {
            // 포인트는 이미 복구됨 → PG 취소만 다시
            String r = wifiService.cancelPg(o, "환불");
            if (!"SUCCESS".equals(r)) throw new WifiException("PG 취소 실패 (" + r + "). PayUp 관리자에서 확인해주세요.");
            wifiMapper.changePaymentStatus(o.getId(), "REFUND_FAILED", "REFUNDED", null);
            return;
        }
        if ("DONE".equals(o.getTopupStatus())) {
            throw new WifiException("충전 완료된 주문은 [환불 처리]로 환불해주세요.");
        }
        if (!"PAID".equals(o.getPaymentStatus()) && !"POINT_ONLY".equals(o.getPaymentStatus())) {
            throw new WifiException("환불할 결제가 없습니다.");
        }
        wifiService.failAndRefund(o, "관리자 환불 (" + adminId + ")");
    }

    @Override
    public void cancelTugeOrder(String orderNo, String adminId) {
        WifiOrderDto o = wifiMapper.findOrderByNo(orderNo);
        if (o == null) throw new WifiException("주문이 없습니다.");
        if (StringUtils.isBlank(o.getTugeOrderNo())) throw new WifiException("TUGE 에 접수된 요금제가 없는 주문입니다.");
        if (o.getTugeCancelDt() != null) throw new WifiException("이미 TUGE 취소한 주문입니다.");
        Map<String, Object> r = o.getTugeOrderNo().startsWith(WifiServiceImpl.FAKE_TUGE_PREFIX)
            ? new HashMap<>(Collections.singletonMap("code", "0000")) // dev 가짜 충전
            : tuge.cancelOrder(o.getTugeOrderNo(), o.getDeviceSn());
        if (!TugeDeviceUtil.isOk(r)) throw new WifiException("TUGE 주문 취소 실패 (" + r.get("code") + " " + r.get("msg") + ")");
        wifiMapper.markTugeCanceled(o.getId());
        // 장비 화면 요금제 목록 캐시(5분)를 지워 취소가 바로 보이게
        redisTemplate.delete(java.util.Arrays.asList("wifi:od:" + o.getDeviceSn(), "wifi:st:" + o.getDeviceSn()));
        log.info("[WIFI] TUGE 주문 취소 orderNo={} tugeOrderNo={} by={}", orderNo, o.getTugeOrderNo(), adminId);
    }

    @Override
    public void processRefund(String orderNo, int refundKrw, int refundPoint, String memo, String adminId) {
        WifiOrderDto o = wifiMapper.findOrderByNo(orderNo);
        if (o == null) throw new WifiException("주문이 없습니다.");
        String from = o.getPaymentStatus();
        if (!"PAID".equals(from) && !"POINT_ONLY".equals(from) && !"PARTIAL_REFUNDED".equals(from)) {
            throw new WifiException("환불할 수 있는 결제 상태가 아닙니다.");
        }
        if (!"DONE".equals(o.getTopupStatus())) throw new WifiException("충전 전/실패 주문은 [환불] 버튼(결제 취소)을 사용해주세요.");
        int leftKrw = o.getPayKrw() - o.getRefundKrw();
        int leftPoint = o.getPointUsed() - o.getRefundPoint();
        if (refundKrw < 0 || refundKrw > leftKrw) throw new WifiException("환불 금액은 0 ~ " + leftKrw + "원(남은 결제금액) 사이로 입력해주세요.");
        if (refundPoint < 0 || refundPoint > leftPoint) throw new WifiException("돌려줄 포인트는 0 ~ " + leftPoint + "P(남은 포인트) 사이로 입력해주세요.");
        if (refundKrw == 0 && refundPoint == 0) throw new WifiException("환불 금액이나 포인트를 입력해주세요.");
        if (o.getSubscriptionId() != null) { // 자동충전: 시작 전 요금제 전액 환불만 (빌링 API 에 부분취소 없음)
            if (o.getPlanStatus() != null && !"NOTACTIVE".equals(o.getPlanStatus())) throw new WifiException("사용을 시작한 자동충전 요금제는 환불하지 않아요.");
            if (refundKrw != leftKrw || refundPoint != leftPoint) throw new WifiException("자동충전 주문은 전액 환불만 돼요. 금액 " + leftKrw + "원, 포인트 " + leftPoint + "P 를 넣어주세요.");
        }


        String pgNote = "";
        if (refundKrw > 0) {
            boolean ok;
            if (o.getRefundKrw() == 0 && refundKrw == o.getPayKrw()) { // 처음부터 전액이면 일반 취소, 이미 부분취소했으면 남은 금액도 부분취소
                ok = "SUCCESS".equals(wifiService.cancelPg(o, "환불"));
            } else {
                String partId = payUpService.partCancelPayment(o.getPgTransactionId(), refundKrw, "포켓와이파이 부분환불");
                ok = partId != null;
                pgNote = ok ? " [부분취소 " + partId + "]" : "";
            }
            if (!ok) throw new WifiException("PG 취소 실패. PayUp 관리자에서 확인해주세요.");
        }

        int totalKrw = o.getRefundKrw() + refundKrw;
        int totalPoint = o.getRefundPoint() + refundPoint;
        boolean full = totalKrw == o.getPayKrw() && totalPoint == o.getPointUsed();
        String note = StringUtils.abbreviate(StringUtils.trimToEmpty(memo) + pgNote + " (" + adminId + ")", 500);
        if (wifiMapper.completeRefund(o.getId(), from, full ? "REFUNDED" : "PARTIAL_REFUNDED",
                o.getRefundKrw(), o.getRefundPoint(), totalKrw, totalPoint, note) == 0) {
            throw new WifiException("이미 처리된 주문입니다. 새로고침 후 확인해주세요.");
        }
        if (refundPoint > 0) {
            wifiMapper.addPoint(o.getMemberId(), refundPoint);
            orderLog(o, refundPoint, "REFUND", adminId, "환불 " + orderNo);
        }
        if (o.getSubscriptionId() != null) autoCharge.cancelIfActive(o.getSubscriptionId(), "REFUND"); // 대기 요금제를 환불하면 자동충전도 끔 (안 끄면 바로 다시 결제됨)
        // 결제 적립 포인트는 환불한 금액 비율만큼 회수 (잔액이 모자라면 남은 만큼만)
        int claw = o.getPayKrw() == 0 ? 0 : (int) ((long) o.getEarnPoint() * refundKrw / o.getPayKrw());
        if (claw > 0) {
            WifiMemberDto m = wifiMapper.findMemberById(o.getMemberId());
            int take = Math.min(claw, m == null ? 0 : m.getPointBalance());
            if (take > 0 && wifiMapper.usePoint(o.getMemberId(), take) > 0) orderLog(o, -take, "EARN_CANCEL", adminId, "환불로 적립 취소 " + orderNo);
        }

        WifiMemberDto m = wifiMapper.findMemberById(o.getMemberId());
        if (m != null && m.getTel() != null) {
            StringBuilder b = new StringBuilder("[이심시티] 포켓와이파이 환불이 처리되었습니다.");
            if (refundKrw > 0) b.append(" 결제 ").append(String.format("%,d", refundKrw)).append("원 취소(카드사에 따라 3~7영업일 소요).");
            if (refundPoint > 0) b.append(" 포인트 ").append(String.format("%,d", refundPoint)).append("P 복구.");
            smsSender.talk(m.getTel(), WifiSmsSender.WF_REFUND_DONE,
                WifiSmsSender.params("orderNo", orderNo, "productName", o.getProductName(),
                    "refundAmount", WifiSmsSender.won(refundKrw), "refundPoint", WifiSmsSender.won(refundPoint)), b.toString());
        }
    }

    @Override
    public void rejectRefund(String orderNo, String memo, String adminId) {
        WifiOrderDto o = wifiMapper.findOrderByNo(orderNo);
        if (o == null) throw new WifiException("주문이 없습니다.");
        String reason = StringUtils.trimToEmpty(memo);
        if (reason.isEmpty()) throw new WifiException("반려 사유를 입력해주세요. 고객에게 문자로 안내됩니다.");
        if (wifiMapper.rejectRefund(o.getId(), StringUtils.abbreviate(reason, 500)) == 0) { // 고객에게 보이는 사유라 관리자 ID 는 로그로만
            throw new WifiException("환불 신청 상태가 아닙니다.");
        }
        log.info("[WIFI] 환불 반려 orderNo={} admin={}", orderNo, adminId);
        WifiMemberDto m = wifiMapper.findMemberById(o.getMemberId());
        if (m != null && m.getTel() != null) {
            smsSender.talk(m.getTel(), WifiSmsSender.WF_REFUND_REJECT,
                WifiSmsSender.params("orderNo", orderNo, "productName", o.getProductName(), "reason", StringUtils.abbreviate(reason, 200)),
                "[이심시티] 포켓와이파이 환불 신청이 반려되었습니다. 사유: " + StringUtils.abbreviate(reason, 60));
        }
    }

    private void orderLog(WifiOrderDto o, int amount, String reason, String adminId, String memo) {
        WifiPointLogDto pl = new WifiPointLogDto();
        pl.setMemberId(o.getMemberId());
        pl.setAmount(amount);
        pl.setReason(reason);
        pl.setOrderId(o.getId());
        pl.setAdminId(adminId);
        pl.setMemo(memo);
        wifiMapper.insertPointLog(pl);
    }

    @Override
    public Map<String, Object> balance() {
        Map<String, Object> res = tuge.getBalance();
        if (!TugeDeviceUtil.isOk(res)) throw new WifiException("잔액 조회 실패 (" + res.get("code") + " " + res.get("msg") + ")");
        Object d = res.get("data");
        return d instanceof Map ? (Map<String, Object>) d : new HashMap<>();
    }

    /* ===================== 공통 ===================== */

    private static void paging(Map<String, Object> param) {
        int page = Math.max(1, intOrDefault(param.get("pageNo"), 1));
        int size = Math.min(500, Math.max(1, intOrDefault(param.get("size"), 20)));
        param.put("offset", (page - 1) * size);
        param.put("size", size);
    }

    private static int intOrDefault(Object o, int def) {
        Integer i = intOrNull(o);
        return i == null ? def : i;
    }

    private static Integer intOrNull(Object o) {
        if (o == null) return null;
        if (o instanceof Number) return ((Number) o).intValue();
        try {
            return (int) Double.parseDouble(o.toString().trim());
        } catch (Exception e) {
            return null;
        }
    }

    private static String str(Object o) {
        return o == null ? null : o.toString();
    }
}
