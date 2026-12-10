package com.naver.naverspabackend.service.shop;

import com.naver.naverspabackend.dto.ShopOrderDto;
import com.naver.naverspabackend.dto.WifiMemberDto;
import com.naver.naverspabackend.dto.WifiPointLogDto;
import com.naver.naverspabackend.exception.WifiException;
import com.naver.naverspabackend.mybatis.mapper.ShopMapper;
import com.naver.naverspabackend.mybatis.mapper.WifiMapper;
import com.naver.naverspabackend.service.wifi.WifiSmsSender;
import java.io.InputStream;
import java.math.BigDecimal;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.DataFormatter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.ss.usermodel.WorkbookFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 자사몰 리뷰: 산 회원만, 주문 1건당 1개. eSIM 은 발급 완료, 장비는 배송 완료(또는 발송 3일 뒤)부터.
 * 리뷰 포인트 = 실제 결제 금액 × 비율(글/사진). 기본값 TB_CODE(SHOP), 상품마다 덮어쓰기. 답글은 관리자만
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShopReviewService {

    public static final String[] SETTING_CODES = {"RVTXT", "RVPHO", "RVMIN", "RVMAX", "ESEARN"};
    private static final int MAX_IMAGES = 5;
    private static final long SHIPPED_AUTO_DAYS = 3;

    private final ShopMapper shopMapper;
    private final WifiMapper wifiMapper;
    private final WifiSmsSender smsSender;

    @Value("${server-origin}")
    private String serverOrigin;

    @Value("${wifi.pointValidDays:365}")
    private int pointValidDays;

    /** 리뷰 요청 알림톡 (SH_REVIEW_ASK 승인 뒤 true) */
    @Value("${shop.reviewAskEnabled:false}")
    private boolean reviewAskEnabled;

    @Value("${shop.appUrl:https://www.esimcity.co.kr/shop}")
    private String shopAppUrl;

    /** 리뷰 포인트: base(원) × rate(%) 를 100P 단위로, 최소·최대 적용. rate 0 이면 지급 안 함 */
    static int reviewPoint(int base, double rate, int min, int max) {
        if (rate <= 0) return 0;
        int p = (int) Math.round(base * rate / 100 / 100.0) * 100;
        p = Math.max(min, p);
        return max > 0 ? Math.min(max, p) : p;
    }

    /** 리뷰를 쓸 수 없는 이유 (쓸 수 있으면 null) */
    static String notReviewable(ShopOrderDto o, Date now) {
        String pay = o.getPaymentStatus();
        if (!"PAID".equals(pay) && !"POINT_ONLY".equals(pay) && !"PARTIAL_REFUNDED".equals(pay)) return "결제가 끝난 주문만 리뷰를 쓸 수 있어요.";
        if ("REQUESTED".equals(o.getRefundStatus())) return "환불 신청 중인 주문은 리뷰를 쓸 수 없어요.";
        if ("DEVICE".equals(o.getProductType())) {
            if ("DELIVERED".equals(o.getShipStatus())) return null;
            boolean longShipped = "SHIPPED".equals(o.getShipStatus()) && o.getShippedDt() != null
                && now.getTime() - o.getShippedDt().getTime() >= SHIPPED_AUTO_DAYS * 86_400_000L;
            return longShipped ? null : "상품을 받은 뒤에 리뷰를 쓸 수 있어요.";
        }
        return "DONE".equals(o.getIssueStatus()) ? null : "eSIM 을 받은 뒤에 리뷰를 쓸 수 있어요.";
    }

    /** 상품의 리뷰 포인트 정책 {textRate, photoRate, minPoint, maxPoint}: 상품 값 → 기본값 */
    public Map<String, Number> policy(String code) {
        Map<String, Object> d = settings();
        Map<String, Object> p = code == null ? null : shopMapper.selectReviewPolicy(code);
        Map<String, Number> r = new HashMap<>();
        r.put("textRate", num(p, "reviewTextRate", num(d, "RVTXT", 0)).doubleValue());
        r.put("photoRate", num(p, "reviewPhotoRate", num(d, "RVPHO", 0)).doubleValue());
        r.put("minPoint", num(p, "reviewMinPoint", num(d, "RVMIN", 0)).intValue());
        r.put("maxPoint", num(p, "reviewMaxPoint", num(d, "RVMAX", 0)).intValue());
        return r;
    }

    private static Number num(Map<String, Object> m, String k, Number def) {
        Object v = m == null ? null : m.get(k);
        if (v instanceof Number) return (Number) v;
        try {
            return v == null || StringUtils.isBlank(v.toString()) ? def : new BigDecimal(v.toString().trim());
        } catch (NumberFormatException e) {
            return def;
        }
    }

    /** 기본값 {RVTXT: "1", ...} */
    public Map<String, Object> settings() {
        Map<String, Object> m = new HashMap<>();
        for (Map<String, Object> c : shopMapper.selectShopCodes()) m.put(String.valueOf(c.get("codeCd")), c.get("codeValue"));
        return m;
    }

    public void saveSettings(Map<String, Object> values) {
        for (String cd : SETTING_CODES) {
            String v = StringUtils.trimToEmpty(values.get(cd) == null ? null : values.get(cd).toString());
            if (!v.matches("\\d{1,6}(\\.\\d{1,2})?")) throw new WifiException(cd + " 값을 0 이상 숫자로 입력해 주세요.");
            if (("RVTXT".equals(cd) || "RVPHO".equals(cd) || "ESEARN".equals(cd)) && new BigDecimal(v).compareTo(BigDecimal.valueOf(100)) > 0) throw new WifiException("비율은 100% 이하로 입력해 주세요.");
            shopMapper.saveShopCode(cd, v);
        }
    }

    private int pointFor(ShopOrderDto o, boolean photo) {
        Map<String, Number> p = policy(o.getProductCode());
        double rate = (photo ? p.get("photoRate") : p.get("textRate")).doubleValue();
        return reviewPoint(Math.max(0, o.getPayKrw() - o.getRefundKrw()), rate, p.get("minPoint").intValue(), p.get("maxPoint").intValue());
    }

    /* ---------- 공개 ---------- */

    /** 상품 리뷰 {avg, count, photoCount, list, ext:{avg, count}}. 작성자는 휴대폰 가림. ext = 네이버 리뷰 건수·평점만 (글은 작성자 동의 없이 못 씀, 구글 별점엔 안 씀) */
    public Map<String, Object> productReviews(String code) {
        Map<String, Object> r = new HashMap<>(shopMapper.selectReviewSummary(code));
        // shortcut: 최신 50개만. 리뷰가 많아지면 페이지 나누기
        List<Map<String, Object>> list = shopMapper.selectReviews(code, 50);
        for (Map<String, Object> v : list) {
            String tel = (String) v.remove("tel");
            v.put("writer", tel == null || tel.length() < 4 ? "구매자" : "****" + tel.substring(tel.length() - 4));
            v.put("images", images((String) v.get("images")));
        }
        r.put("list", list);
        r.put("ext", shopMapper.selectExtReviewSummary(code));
        return r;
    }

    private static List<String> images(String s) {
        return s == null ? new ArrayList<>() : Arrays.stream(s.split("\n")).map(String::trim).filter(x -> !x.isEmpty()).collect(Collectors.toList());
    }

    /* ---------- 네이버 리뷰 엑셀 (판매자센터 > 리뷰관리 > 엑셀 다운로드) ---------- */

    /** "2026.12.08. 11:31:28" → Date */
    static Date naverDate(String s) throws ParseException {
        String t = s.trim().replaceAll("\\.\\s*", "-").replaceAll("-$", "").replaceAll("-(\\d{2}:)", " $1");
        return new SimpleDateFormat(t.length() > 10 ? "yyyy-MM-dd HH:mm:ss" : "yyyy-MM-dd").parse(t);
    }

    /**
     * 건수·평점만 저장 (리뷰 글·작성자는 네이버 안내상 동의 없이 자사몰 노출 불가). 별점 상관없이 전부 (골라 넣으면 기만광고). 전시상태가 정상인 것만 넣고, 블라인드 등으로 바뀐 건 이미 넣었으면 숨김.
     * 같은 리뷰글번호는 다시 올리면 별점·내용·전시상태만 갱신. 상품: 상품주문번호 → 네이버 주문 → 원상품번호, 안 되면 상품명
     */
    @Transactional
    public Map<String, Object> importNaverReviews(InputStream in) throws Exception {
        int inserted = 0, updated = 0, same = 0, noProduct = 0, bad = 0, notShown = 0;
        Set<String> missingNames = new LinkedHashSet<>();
        Map<String, String> codeByNo = new HashMap<>(); // 상품번호 → 상품코드 (한 번 찾으면 재사용)
        DataFormatter fmt = new DataFormatter();
        try (Workbook wb = WorkbookFactory.create(in)) {
            Sheet sh = wb.getSheetAt(0);
            Map<String, Integer> col = new HashMap<>();
            for (Cell c : sh.getRow(0)) col.put(fmt.formatCellValue(c).trim(), c.getColumnIndex());
            for (String need : new String[] {"상품번호", "상품명", "구매자평점", "리뷰등록일", "리뷰글번호", "전시상태", "상품주문번호"}) {
                if (!col.containsKey(need)) throw new IllegalArgumentException("네이버 리뷰 엑셀이 아니에요. '" + need + "' 칸이 없어요.");
            }
            for (int i = 1; i <= sh.getLastRowNum(); i++) {
                Row r = sh.getRow(i);
                if (r == null) continue;
                Function<String, String> v = k -> StringUtils.trimToNull(fmt.formatCellValue(r.getCell(col.get(k))));
                String key = v.apply("리뷰글번호");
                int rating = (int) Math.round(Double.parseDouble(StringUtils.defaultIfEmpty(v.apply("구매자평점"), "0")));
                if (key == null || rating < 1 || rating > 5 || v.apply("리뷰등록일") == null) { bad++; continue; }
                if (!"정상".equals(v.apply("전시상태"))) { shopMapper.hideExtReview(key); notShown++; continue; }
                String no = StringUtils.defaultString(v.apply("상품번호")), name = v.apply("상품명");
                String code = codeByNo.get(no);
                if (code == null) {
                    String po = v.apply("상품주문번호");
                    code = po == null ? null : shopMapper.findCodeByNaverProductOrder(po);
                    if (code == null && name != null) code = shopMapper.findCodeByListingName(name);
                    if (code != null) codeByNo.put(no, code);
                }
                if (code == null) { noProduct++; missingNames.add(no + " " + StringUtils.defaultString(name)); continue; }
                Map<String, Object> p = new HashMap<>();
                p.put("sourceKey", key);
                p.put("productCode", code);
                p.put("rating", rating);
                p.put("reviewDt", naverDate(v.apply("리뷰등록일")));
                int n = shopMapper.upsertExtReview(p);
                if (n == 1) inserted++; else if (n == 2) updated++; else same++;
            }
        }
        Map<String, Object> res = new LinkedHashMap<>();
        res.put("inserted", inserted);
        res.put("updated", updated);
        res.put("same", same);
        res.put("noProduct", noProduct);
        res.put("bad", bad);
        res.put("notShown", notShown);
        res.put("missingProducts", new ArrayList<>(missingNames));
        return res;
    }

    /* ---------- 리뷰 요청 알림톡 ---------- */

    /** 매일 11시: 구매 7일 지났는데 리뷰 안 쓴 주문에 1회 (eSIM·장비 같음) */
    @Scheduled(cron = "0 0 11 * * *", zone = "Asia/Seoul")
    public void askReviews() {
        if (!reviewAskEnabled) return;
        Date now = new Date();
        int sent = 0;
        for (ShopOrderDto o : shopMapper.reviewAskTargets()) {
            try {
                if (notReviewable(o, now) != null) continue; // 장비 아직 배송 중 등 → 14일까지 다음 날 다시
                int photo = pointFor(o, true);
                if (photo <= 0 || shopMapper.markReviewAsk(o.getId()) == 0) continue;
                int text = pointFor(o, false);
                smsSender.talk(o.getTel(), WifiSmsSender.SH_REVIEW_ASK, WifiSmsSender.params("productName", o.getProductName(),
                        "textPoint", WifiSmsSender.won(text), "photoPoint", WifiSmsSender.won(photo), "orderNo", o.getOrderNo()),
                    "[이심시티] " + o.getProductName() + " 잘 쓰셨나요? 리뷰 남기면 최대 " + WifiSmsSender.won(photo) + "P 적립 " + shopAppUrl + "/order/" + o.getOrderNo());
                sent++;
            } catch (Exception e) {
                log.error("[SHOP] 리뷰 요청 오류 orderNo={}", o.getOrderNo(), e);
            }
        }
        if (sent > 0) log.info("[SHOP] 리뷰 요청 알림톡 {}건", sent);
    }

    /* ---------- 손님 ---------- */

    private ShopOrderDto ownOrder(WifiMemberDto member, String orderNo) {
        ShopOrderDto o = shopMapper.findOrderByNo(orderNo);
        if (o == null || !o.getMemberId().equals(member.getId())) throw new WifiException("주문을 찾을 수 없습니다.");
        return o;
    }

    /** 주문 화면용: 내 리뷰(숨김 포함), 쓸 수 없는 이유, 받을 포인트 */
    public Map<String, Object> myReview(WifiMemberDto member, String orderNo) {
        ShopOrderDto o = ownOrder(member, orderNo);
        Map<String, Object> rv = shopMapper.findReviewByOrderId(o.getId());
        if (rv != null) rv.put("images", images((String) rv.get("images")));
        Map<String, Object> r = new HashMap<>();
        r.put("review", rv);
        r.put("blocked", notReviewable(o, new Date()));
        r.put("textPoint", pointFor(o, false));
        r.put("photoPoint", pointFor(o, true));
        return r;
    }

    /** 리뷰 쓰기·고치기. 사진이 생기거나 없어지면 포인트를 그만큼 더 주거나 회수 */
    @Transactional
    public void save(WifiMemberDto member, String orderNo, Integer rating, String content, List<String> imageList) {
        ShopOrderDto o = ownOrder(member, orderNo);
        String blocked = notReviewable(o, new Date());
        if (blocked != null) throw new WifiException(blocked);
        if (rating == null || rating < 1 || rating > 5) throw new WifiException("별점을 골라 주세요.");
        String text = StringUtils.trimToEmpty(content);
        if (text.length() < 5 || text.length() > 2000) throw new WifiException("리뷰는 5자 이상 2,000자 이내로 써 주세요.");
        List<String> imgs = imageList == null ? new ArrayList<>() : imageList.stream().map(StringUtils::trimToEmpty).filter(s -> !s.isEmpty()).collect(Collectors.toList());
        if (imgs.size() > MAX_IMAGES) throw new WifiException("사진은 " + MAX_IMAGES + "장까지 올릴 수 있어요.");
        String base = serverOrigin + "/file/";
        for (String u : imgs) {
            // 우리 서버에 올린 사진만 (다른 곳 주소로 추적·광고 이미지 못 넣게)
            if (!u.startsWith(base) || !u.substring(base.length()).matches("[A-Za-z0-9._-]{1,120}")) throw new WifiException("사진을 다시 올려 주세요.");
        }
        boolean photo = !imgs.isEmpty();
        Map<String, Object> old = shopMapper.findReviewByOrderId(o.getId());
        Map<String, Object> p = new HashMap<>();
        p.put("rating", rating);
        p.put("content", text);
        p.put("images", photo ? String.join("\n", imgs) : null);
        if (old == null) {
            int point = pointFor(o, photo);
            p.put("shopOrderId", o.getId());
            p.put("memberId", member.getId());
            p.put("productCode", o.getProductCode());
            p.put("point", 0);
            shopMapper.insertReview(p);
            long id = ((Number) p.get("id")).longValue();
            if (point > 0) shopMapper.setReviewPoint(id, grant(o.getMemberId(), point, "리뷰 적립 " + orderNo));
            smsSender.alertAdmin("SH_ADM_REVIEW", WifiSmsSender.params("orderNo", orderNo, "rating", String.valueOf(rating)),
                "자사몰 새 리뷰 ★" + rating + " " + StringUtils.abbreviate(o.getProductName(), 30));
            return;
        }
        if (!"Y".equals(old.get("visibleYn"))) throw new WifiException("숨김 처리된 리뷰는 고칠 수 없어요. 고객센터로 문의해 주세요.");
        long id = ((Number) old.get("id")).longValue();
        p.put("id", id);
        shopMapper.updateReview(p);
        boolean hadPhoto = StringUtils.isNotBlank((String) old.get("images"));
        if (hadPhoto != photo) {
            int now = ((Number) old.get("point")).intValue();
            int target = pointFor(o, photo);
            int changed = target > now ? grant(o.getMemberId(), target - now, "사진 리뷰 추가 적립 " + orderNo)
                : -claw(o.getMemberId(), now - target, "사진 삭제로 리뷰 적립 일부 취소 " + orderNo);
            shopMapper.setReviewPoint(id, now + changed);
        }
    }

    @Transactional
    public void delete(WifiMemberDto member, String orderNo) {
        ShopOrderDto o = ownOrder(member, orderNo);
        Map<String, Object> old = shopMapper.findReviewByOrderId(o.getId());
        if (old == null) throw new WifiException("리뷰가 없어요.");
        int point = ((Number) old.get("point")).intValue();
        if (point > 0) claw(o.getMemberId(), point, "리뷰 삭제로 적립 취소 " + orderNo);
        shopMapper.deleteReview(((Number) old.get("id")).longValue());
    }

    /** 주문 전액 환불 때 리뷰 포인트 회수 (리뷰 글은 남김) */
    public void onFullRefund(ShopOrderDto o) {
        Map<String, Object> old = shopMapper.findReviewByOrderId(o.getId());
        if (old == null) return;
        int point = ((Number) old.get("point")).intValue();
        if (point <= 0) return;
        claw(o.getMemberId(), point, "환불로 리뷰 적립 취소 " + o.getOrderNo());
        shopMapper.setReviewPoint(((Number) old.get("id")).longValue(), 0);
    }

    /* ---------- 관리자 ---------- */

    /** 숨김·다시 보이기. 숨길 때 reclaim=true 면 리뷰 포인트 회수 (다시 보여도 자동으로 돌려주지 않음) */
    @Transactional
    public void setVisible(long id, boolean visible, boolean reclaim, String memo) {
        Map<String, Object> rv = shopMapper.findReviewById(id);
        if (rv == null) throw new WifiException("리뷰가 없어요.");
        shopMapper.setReviewVisible(id, visible ? "Y" : "N", visible ? null : StringUtils.abbreviate(StringUtils.trimToNull(memo), 300));
        int point = ((Number) rv.get("point")).intValue();
        if (!visible && reclaim && point > 0) {
            claw(((Number) rv.get("memberId")).longValue(), point, "리뷰 숨김으로 적립 취소 (주문 " + rv.get("orderNo") + ")");
            shopMapper.setReviewPoint(id, 0);
        }
    }

    public void reply(long id, String reply) {
        String r = StringUtils.trimToNull(reply);
        if (r != null && r.length() > 2000) throw new WifiException("답글은 2,000자 이내로 써 주세요.");
        if (shopMapper.setReviewReply(id, r) == 0) throw new WifiException("리뷰가 없어요.");
    }

    /* ---------- 포인트 ---------- */

    private int grant(long memberId, int amount, String memo) {
        wifiMapper.addPoint(memberId, amount);
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DATE, pointValidDays);
        wifiMapper.extendPointExpire(memberId, c.getTime());
        pointLog(memberId, amount, "REVIEW", memo);
        return amount;
    }

    /** 회수: 잔액이 모자라면 남은 만큼만. 실제로 뺀 포인트 */
    private int claw(long memberId, int amount, String memo) {
        WifiMemberDto m = wifiMapper.findMemberById(memberId);
        int take = Math.min(amount, m == null ? 0 : m.getPointBalance());
        if (take <= 0 || wifiMapper.usePoint(memberId, take) == 0) return 0;
        pointLog(memberId, -take, "REVIEW_CANCEL", memo);
        return take;
    }

    private void pointLog(long memberId, int amount, String reason, String memo) {
        WifiPointLogDto pl = new WifiPointLogDto();
        pl.setMemberId(memberId);
        pl.setAmount(amount);
        pl.setReason(reason);
        pl.setMemo(memo);
        wifiMapper.insertPointLog(pl);
    }
}
