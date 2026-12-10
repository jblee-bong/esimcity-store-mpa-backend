package com.naver.naverspabackend.service.wifi;

import com.naver.naverspabackend.dto.WifiDeviceDto;
import com.naver.naverspabackend.dto.WifiMemberDto;
import com.naver.naverspabackend.dto.WifiOrderDto;
import com.naver.naverspabackend.dto.WifiProductDto;
import com.naver.naverspabackend.dto.WifiSubscriptionDto;
import com.naver.naverspabackend.exception.WifiException;
import com.naver.naverspabackend.mybatis.mapper.WifiMapper;
import com.naver.naverspabackend.service.payup.PayUpBilling;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;

/**
 * 포켓와이파이 자동충전. 규칙: 다음 요금제를 항상 1개만 미리 넣어둔다 (TUGE 가 앞 요금제가 끝나면 자동으로 이어 줌).
 * 설계: private-document2/이심시티/_docs/포켓와이파이/자동충전_설계_20261210.md
 */
@Slf4j
@Service
public class WifiAutoCharge {

    static final ZoneId KST = ZoneId.of("Asia/Seoul");
    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    /** 끊김형 요금제: 이만큼 쓰면 다음 요금제 결제 (사용량이 늦게 들어와서 여유를 둠) */
    static final int DATA_TRIGGER_PERCENT = 85;
    /** 첫 실패 + 10분 간격 재시도 6번 = 1시간 */
    static final int MAX_FAIL = 7;

    @Autowired
    private WifiMapper wifiMapper;
    @Autowired
    private WifiService wifiService;
    @Autowired
    private WifiPricing pricing;
    @Autowired
    private PayUpBilling billing;
    @Autowired
    private WifiSmsSender smsSender;
    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Value("${wifi.publicUrl:https://www.esimcity.co.kr/api}")
    private String publicUrl;
    @Value("${wifi.tugeFake:false}")
    private boolean tugeFake;

    /* ===================== 판단 ===================== */

    /** 지켜보는 요금제를 보고 지금 결제할지. 반환: PERIOD / DATA / RECOVER, 아니면 null */
    static String decide(WifiOrderDto o, WifiProductDto p, LocalDateTime now) {
        if (o == null) return null;
        if ("FAILED".equals(o.getTopupStatus())) return "RECOVER";                 // 자동결제 후 충전 실패(결제는 취소됨) → 다시 (실패 횟수로 해지까지)
        if (!"DONE".equals(o.getTopupStatus())) return null;                       // 충전 중
        if (!"PAID".equals(o.getPaymentStatus()) && !"POINT_ONLY".equals(o.getPaymentStatus())) return null; // 환불된 주문
        String st = o.getPlanStatus();
        if ("USED".equals(st) || "EXPIRED".equals(st)) return "RECOVER";           // 놓쳤음: 이미 끝났는데 다음 게 없음
        if (!"INUSE".equals(st)) return null;                                     // 시작 전(안 켬) / 취소됨
        if (o.getPlanEndDt() != null && o.getPlanEndDt().compareTo(now.plusHours(24).format(TS)) <= 0) return "PERIOD";
        Integer total = totalMb(p, o.getOrderPeriod());
        // 사용량은 약 1시간 늦게 반영(TUGE) → 85% 또는 남은 양 1GB 이하(작은 용량은 절반)면 미리 결제
        if (total != null && o.getDataUsageMb() != null && (o.getDataUsageMb() * 100L >= (long) total * DATA_TRIGGER_PERCENT
                || total - o.getDataUsageMb() <= Math.min(DATA_TRIGGER_REMAIN_MB, total / 2))) return "DATA";
        return null;
    }

    static final int DATA_TRIGGER_REMAIN_MB = 1024;
    static final int DAILY_MIN_DAYS = 5;

    /** 자동충전을 켤 수 없는 요금제면 사유. 데일리는 저속형 + 5일 이상만 (1일짜리는 매일 결제, 끊김형은 소진 처리 불명확) */
    public static String blockReason(WifiProductDto p, int period) {
        if (p.isDateStart()) return "날짜를 골라 쓰는 요금제는 자동충전을 켤 수 없어요.";
        if ("DAILY".equals(p.getProductType())) {
            if (!p.isSlowAfter()) return "다 쓰면 끊기는 데일리 요금제는 자동충전을 켤 수 없어요.";
            if ((p.getDays() == null ? 1 : p.getDays()) * period < DAILY_MIN_DAYS) return "데일리 요금제는 " + DAILY_MIN_DAYS + "일 이상일 때 자동충전을 켤 수 있어요.";
        }
        return null;
    }

    /** 끊김형 총량 요금제의 총 데이터(MB). 저속형·데일리·여러 기간이면 null (데이터로는 판단 안 함) */
    static Integer totalMb(WifiProductDto p, int period) {
        return totalMb(p, period, false);
    }

    private static Integer totalMb(WifiProductDto p, int period, boolean includeSlow) {
        if (p == null || (!includeSlow && p.isSlowAfter()) || "DAILY".equals(p.getProductType()) || period != 1) return null;
        try {
            double v = Double.parseDouble(StringUtils.trimToEmpty(p.getDataTotal()));
            String unit = StringUtils.upperCase(StringUtils.trimToEmpty(p.getDataUnit()));
            if (v <= 0) return null;
            return "GB".equals(unit) ? (int) (v * 1024) : "MB".equals(unit) ? (int) v : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    /* ===================== 카드 등록 (첫 주문) ===================== */

    /** 카드등록 페이지 모델. 등록할 게 없으면 null (결과 화면으로) */
    public Map<String, Object> cardPage(String orderNo, String userAgentHeader) {
        WifiOrderDto order = wifiMapper.findOrderByNo(orderNo);
        WifiSubscriptionDto sub = order == null ? null : wifiMapper.findSubscriptionByFirstOrder(order.getId());
        if (sub == null || !"READY".equals(sub.getStatus())) return null;
        WifiMemberDto member = wifiMapper.findMemberById(order.getMemberId());
        String ua = userAgentHeader != null && userAgentHeader.matches("(?i).*(mobile|android|iphone|ipad).*") ? "MW" : "PC";
        Map<String, Object> r = billing.ready(order.getOrderNo(), Math.max(order.getTotalKrw(), 100), order.getProductName(), "고객",
            member == null ? null : member.getTel(), ua, publicUrl + "/external/wifi/billing/return");
        if (!PayUpBilling.OK.equals(r.get("responseCode")) || r.get("Moid") == null) {
            throw new WifiException("카드 등록 화면을 열지 못했어요. 잠시 후 다시 해주세요. (" + r.get("responseMsg") + ")");
        }
        wifiMapper.setSubscriptionReadyTid(sub.getId(), String.valueOf(r.get("Moid")));
        Map<String, Object> m = new HashMap<>(r);
        m.put("orderNo", order.getOrderNo());
        m.put("itemName", order.getProductName());
        m.put("totalKrw", order.getTotalKrw());
        m.put("pointUsed", order.getPointUsed());
        m.put("amount", order.getPayKrw());
        return m;
    }

    /** 카드등록 창에서 돌아옴 → 빌링키 발급 → 첫 결제. 반환: 결과 화면에 보여줄 주문번호 (못 찾으면 null) */
    public Map<String, String> onCardRegistered(Map<String, String> p) {
        log.info("[WIFI-AUTO] 카드등록 복귀 keys={} code={} Moid={}", p.keySet(), p.get("AuthResultCode"), p.get("Moid"));
        WifiSubscriptionDto sub = p.get("Moid") == null ? null : wifiMapper.findSubscriptionByReadyTid(p.get("Moid"));
        if (sub == null) {
            log.warn("[WIFI-AUTO] 카드등록 복귀: 구독 없음 Moid={}", p.get("Moid"));
            return new HashMap<>();
        }
        WifiOrderDto order = wifiMapper.findOrderById(sub.getFirstOrderId());
        if (!"READY".equals(sub.getStatus())) return result(order, null); // 중복 복귀
        if (!PayUpBilling.OK.equals(p.get("AuthResultCode"))) {
            log.info("[WIFI-AUTO] 카드등록 취소/실패 order={} code={} msg={}", order.getOrderNo(), p.get("AuthResultCode"), p.get("AuthResultMsg"));
            return result(order, StringUtils.defaultIfBlank(p.get("AuthResultMsg"), "카드 인증이 취소됐어요"));
        }
        // 브라우저로 온 값은 믿지 않음: 서버가 cert API 로 확인한 결과만 씀
        String tid = StringUtils.defaultIfBlank(p.get("TID"), p.get("TxTid")); // 규격서 표는 TID, NICE 인증 결과는 TxTid 로 옴
        Map<String, Object> cert = billing.cert(p.get("AuthResultCode"), tid, p.get("AuthToken"), p.get("Moid"));
        String billKey = cert.get("billKey") == null ? null : String.valueOf(cert.get("billKey"));
        if (!PayUpBilling.OK.equals(cert.get("responseCode")) || StringUtils.isBlank(billKey)) {
            log.warn("[WIFI-AUTO] 빌링키 발급 실패 order={} code={} msg={}", order.getOrderNo(), cert.get("responseCode"), cert.get("responseMsg"));
            return result(order, "카드 등록 실패: " + cert.get("responseMsg"));
        }
        String cardName = StringUtils.abbreviate(String.valueOf(cert.getOrDefault("cardName", "")), 50);
        if (wifiMapper.activateSubscription(sub.getId(), billKey, cardName, order.getOrderNo()) == 0) return result(order, null);
        sub.setStatus("ACTIVE");
        sub.setBillKey(billKey);
        sub.setBillOrderNo(order.getOrderNo());
        sub.setCardName(cardName);

        if ("PAY_READY".equals(order.getPaymentStatus()) && order.getPayKrw() == 0) {
            wifiService.billingPaid(order, null); // 포인트로 전액: 카드는 등록만, 결제 없이 포인트 차감·충전
        } else if ("PAY_READY".equals(order.getPaymentStatus())) {
            String err = pay(sub, order);
            if (err != null) { // 첫 결제 실패: 자동충전도 켜지 않음
                cancel(sub, "CARD_FAIL", false);
                return result(order, "결제 실패: " + err);
            }
        }
        if ("FAILED".equals(wifiMapper.findOrderById(order.getId()).getTopupStatus())) { // 첫 충전 실패(결제는 취소됨): 자동충전도 켜지 않음
            cancel(sub, "TOPUP_FAIL", false);
            return result(order, null); // 결과 화면이 "충전 실패, 결제 취소"를 보여줌
        }
        talk(sub, WifiSmsSender.WF_AUTO_ON, "cardName", cardName);
        return result(order, null);
    }

    private static Map<String, String> result(WifiOrderDto order, String fail) {
        Map<String, String> r = new HashMap<>();
        r.put("orderNo", order.getOrderNo());
        if (fail != null) r.put("fail", StringUtils.abbreviate(fail, 100));
        return r;
    }

    /* ===================== 자동 결제 ===================== */

    /** 매시간 (요금제 확인 뒤). notify = 낮 시간이면 D-3 결제 예정 알림도 */
    public void runHourly(boolean notify) {
        if (!billing.isConfigured()) return;
        LocalDateTime now = LocalDateTime.now(KST);
        String inThreeDays = LocalDate.now(KST).plusDays(3).toString();
        for (WifiSubscriptionDto sub : wifiMapper.activeSubscriptions()) {
            try {
                WifiOrderDto o = sub.getLastOrderId() == null ? null : wifiMapper.findOrderById(sub.getLastOrderId());
                WifiProductDto p = wifiMapper.findProduct(sub.getProductCode());
                String reason = decide(o, p, now);
                if (reason != null) {
                    charge(sub, reason);
                } else if (notify && o != null && "INUSE".equals(o.getPlanStatus()) && o.getPlanEndDt() != null
                        && o.getPlanEndDt().startsWith(inThreeDays) && wifiMapper.markAutoNotice(o.getId()) > 0) {
                    Integer price = p == null ? null : pricing.price(p, sub.getOrderPeriod());
                    talk(sub, WifiSmsSender.WF_AUTO_NOTICE, "endDate", o.getPlanEndDt(), "payAmount", price == null ? "-" : WifiSmsSender.won(price));
                }
            } catch (Exception e) {
                log.error("[WIFI-AUTO] 구독 {} 처리 오류", sub.getId(), e);
            }
        }
    }

    /** 10분마다: 결제 실패 재시도 */
    public void runRetry() {
        if (!billing.isConfigured()) return;
        for (WifiSubscriptionDto sub : wifiMapper.retrySubscriptions()) {
            try {
                charge(sub, StringUtils.defaultIfBlank(sub.getRetryReason(), "RECOVER"));
            } catch (Exception e) {
                log.error("[WIFI-AUTO] 구독 {} 재시도 오류", sub.getId(), e);
            }
        }
    }

    /** 다음 요금제 결제 → 충전. 실패면 10분 뒤 재시도, 1시간 넘게 실패하면 해지 */
    void charge(WifiSubscriptionDto sub, String reason) {
        String lock = "wifi:auto:" + sub.getId();
        if (!Boolean.TRUE.equals(redisTemplate.opsForValue().setIfAbsent(lock, "1", 10, TimeUnit.MINUTES))) return;
        try {
            WifiMemberDto member = wifiMapper.findMemberById(sub.getMemberId());
            if (member == null || member.getTel() == null) {
                cancel(sub, "WITHDRAW", false);
                return;
            }
            WifiDeviceDto device = wifiMapper.findDevice(sub.getDeviceSn());
            if (device == null || !sub.getMemberId().equals(device.getMemberId())) { // 해제·다른 사람이 등록한 장비에 결제하지 않음
                cancel(sub, "DEVICE_RELEASE", true);
                return;
            }
            WifiOrderDto order = wifiService.newAutoOrder(sub, reason);
            if (order == null) {
                cancel(sub, "NO_PRODUCT", true);
                return;
            }
            String err = pay(sub, order);
            boolean topupFailed = err == null && "FAILED".equals(wifiMapper.findOrderById(order.getId()).getTopupStatus());
            if (err == null && !topupFailed) {
                wifiMapper.subscriptionPaid(sub.getId(), order.getId()); // 충전 재시도(RETRY) 중이어도 지켜봄 → 나중에 FAILED 면 decide 가 다시
                log.info("[WIFI-AUTO] 결제·충전 sub={} order={} reason={}", sub.getId(), order.getOrderNo(), reason);
                return;
            }
            // 결제 실패, 또는 결제 후 충전 실패(결제는 failAndRefund 가 이미 취소·고객 알림·관리자 알림)
            int fails = sub.getFailCount() + 1;
            if (fails >= MAX_FAIL) {
                cancel(sub, topupFailed ? "TOPUP_FAIL" : "PAY_FAIL", true);
                return;
            }
            wifiMapper.subscriptionPayFailed(sub.getId(), reason);
            if (fails == 1 && !topupFailed) talk(sub, WifiSmsSender.WF_AUTO_FAIL, "payAmount", WifiSmsSender.won(order.getPayKrw()), "reason", StringUtils.abbreviate(err, 40));
        } finally {
            redisTemplate.delete(lock);
        }
    }

    /** 빌링키 결제. 성공이면 null (충전까지 진행), 실패면 사유 */
    private String pay(WifiSubscriptionDto sub, WifiOrderDto order) {
        WifiMemberDto member = wifiMapper.findMemberById(order.getMemberId());
        Map<String, Object> r = billing.pay(sub.getBillKey(), order.getOrderNo(), order.getPayKrw(), order.getProductName(), "고객",
            member == null ? null : member.getTel());
        String tid = r.get("transactionId") == null ? null : String.valueOf(r.get("transactionId"));
        if (PayUpBilling.OK.equals(r.get("responseCode")) && StringUtils.isNotBlank(tid)) {
            wifiService.billingPaid(order, tid);
            return null;
        }
        wifiMapper.changePaymentStatus(order.getId(), "PAY_READY", "PAY_FAILED", null);
        log.warn("[WIFI-AUTO] 결제 실패 sub={} order={} code={} msg={}", sub.getId(), order.getOrderNo(), r.get("responseCode"), r.get("responseMsg"));
        return StringUtils.defaultIfBlank(String.valueOf(r.get("responseMsg")), "결제 실패");
    }

    /* ===================== 해지 ===================== */

    /** 해지: 빌링키 삭제 + 상태 변경. 이미 결제된 대기 요금제는 그대로 (환불은 환불 신청으로) */
    public void cancel(WifiSubscriptionDto sub, String reason, boolean notify) {
        if (sub.getBillKey() != null && !billing.delete(sub.getBillKey(), sub.getBillOrderNo())) {
            smsSender.alertAdmin(WifiSmsSender.WF_ADM_CANCEL_FAIL, WifiSmsSender.params("orderNo", "자동충전 " + sub.getId()),
                "자동충전 빌링키 삭제 실패 구독 " + sub.getId() + " (PayUp 관리자에서 삭제 필요)");
        }
        if (wifiMapper.cancelSubscription(sub.getId(), reason) > 0 && notify) {
            talk(sub, WifiSmsSender.WF_AUTO_OFF, "reason", REASON.getOrDefault(reason, "고객님 요청"));
        }
        log.info("[WIFI-AUTO] 해지 sub={} reason={}", sub.getId(), reason);
    }

    /** 해지 사유 → 알림톡 문구 */
    static final Map<String, String> REASON = new HashMap<>();
    static {
        REASON.put("PAY_FAIL", "결제 실패 (1시간 재시도)");
        REASON.put("TOPUP_FAIL", "충전 실패 (1시간 재시도, 결제는 취소됨)");
        REASON.put("NO_PRODUCT", "요금제 판매 종료");
        REASON.put("REFUND", "환불 처리");
        REASON.put("DEVICE_RELEASE", "장비 등록 해제");
        REASON.put("WITHDRAW", "회원 탈퇴");
        REASON.put("ADMIN", "고객센터 처리");
    }

    /** 장비 등록 해제 전에: 그 장비의 자동충전 해지 + 알림톡. memberId null = 주인 상관없이 (관리자 해제) */
    public void cancelForDevice(String sn, Long memberId) {
        WifiSubscriptionDto sub = wifiMapper.activeSubscriptionOfDevice(sn);
        if (sub != null && (memberId == null || memberId.equals(sub.getMemberId()))) cancel(sub, "DEVICE_RELEASE", true);
    }

    /** 회원 탈퇴 전에 (전화번호가 지워지기 전이라 알림톡 가능) */
    public void cancelForMember(Long memberId) {
        for (WifiSubscriptionDto sub : wifiMapper.activeSubscriptionsOfMember(memberId)) cancel(sub, "WITHDRAW", true);
    }


    /** 구독 id 로 해지 (환불 처리 후 등) */
    public void cancelIfActive(Long subscriptionId, String reason) {
        WifiSubscriptionDto sub = subscriptionId == null ? null : wifiMapper.findSubscription(subscriptionId);
        if (sub != null && "ACTIVE".equals(sub.getStatus())) cancel(sub, reason, true);
    }

    /* ===================== 고객 화면 ===================== */

    /** 장비의 자동충전 상태 (없으면 on=false) */
    public Map<String, Object> status(WifiMemberDto member, String sn) {
        WifiSubscriptionDto sub = wifiMapper.activeSubscriptionOfDevice(sn);
        Map<String, Object> r = new LinkedHashMap<>();
        boolean mine = sub != null && sub.getMemberId().equals(member.getId());
        r.put("available", billing.isConfigured());
        r.put("on", mine);
        if (mine) {
            r.put("cardName", sub.getCardName());
            r.put("productName", StringUtils.removeStart(sub.getProductName(), "[자동충전] "));
            r.put("retrying", sub.getNextRetryDt() != null);
        }
        return r;
    }

    public void cancelByUser(WifiMemberDto member, String sn) {
        WifiSubscriptionDto sub = wifiMapper.activeSubscriptionOfDevice(sn);
        if (sub == null || !sub.getMemberId().equals(member.getId())) throw new WifiException("자동충전 중인 장비가 아니에요.");
        cancel(sub, "USER", true);
    }

    public List<WifiSubscriptionDto> adminList() {
        return wifiMapper.adminSubscriptionList();
    }

    /* ===================== dev 테스트 (wifi.tugeFake=true 일 때만) ===================== */

    /**
     * 가짜 충전 주문의 요금제 상태를 바꾸고 지금 판단 결과를 보여줌. orderNo 비우면 장비 구독이 지켜보는 주문.
     * endHours = 지금부터 몇 시간 뒤 종료, pct = 총량 대비 사용률(%)
     */
    public Map<String, Object> devSetPlan(String sn, String orderNo, String status, Integer endHours, Integer pct, Integer usageMb) {
        if (!tugeFake) throw new WifiException("dev 가짜 모드(wifi.tugeFake)에서만 쓸 수 있어요.");
        WifiSubscriptionDto sub = sn == null ? null : wifiMapper.activeSubscriptionOfDevice(sn.trim().toUpperCase());
        WifiOrderDto o = StringUtils.isNotBlank(orderNo) ? wifiMapper.findOrderByNo(orderNo)
            : sub == null || sub.getLastOrderId() == null ? null : wifiMapper.findOrderById(sub.getLastOrderId());
        if (o == null) throw new WifiException("주문을 찾지 못했어요 (sn 의 자동충전이 켜져 있는지 확인).");
        if (o.getTugeOrderNo() == null || !o.getTugeOrderNo().startsWith("FAKE-")) throw new WifiException("가짜 충전 주문만 바꿀 수 있어요.");
        if (sub == null && o.getSubscriptionId() != null) sub = wifiMapper.findSubscription(o.getSubscriptionId());
        WifiProductDto p = wifiMapper.findProduct(o.getProductCode());
        LocalDateTime now = LocalDateTime.now(KST);
        String st = StringUtils.defaultIfBlank(status, StringUtils.defaultIfBlank(o.getPlanStatus(), "INUSE")).toUpperCase();
        String start = "NOTACTIVE".equals(st) ? null : StringUtils.defaultIfBlank(o.getPlanStartDt(), now.format(TS));
        String end = "NOTACTIVE".equals(st) ? null : endHours != null ? now.plusHours(endHours).format(TS)
            : StringUtils.defaultIfBlank(o.getPlanEndDt(), now.plusDays(30).format(TS));
        Integer total = totalMb(p, o.getOrderPeriod());
        Integer gauge = p != null && "DAILY".equals(p.getProductType()) ? p.getDailyHighSpeedMb() // 데일리: 하루 고속량 기준 = 오늘 사용량
            : totalMb(p, 1, true); // 화면 게이지용: 저속형도 총량 기준 (자동충전 판단은 위 total)
        Integer usage = usageMb != null ? usageMb : pct != null && gauge != null ? (int) ((long) gauge * pct / 100) : o.getDataUsageMb();
        wifiMapper.updatePlan(o.getId(), st, start, end, usage);
        o = wifiMapper.findOrderById(o.getId());
        String nextStarted = null;
        if ("USED".equals(st) || "EXPIRED".equals(st)) { // TUGE 처럼: 끝나면 대기 중인 다음 요금제가 바로 시작
            for (WifiOrderDto n : wifiMapper.fakeTugeOrders(o.getDeviceSn())) {
                if (n.getId().equals(o.getId()) || (n.getPlanStatus() != null && !"NOTACTIVE".equals(n.getPlanStatus()))) continue;
                WifiProductDto np = wifiMapper.findProduct(n.getProductCode());
                int days = (np == null || np.getDays() == null ? 30 : np.getDays()) * Math.max(1, n.getOrderPeriod());
                wifiMapper.updatePlan(n.getId(), "INUSE", now.format(TS), now.plusDays(days).format(TS), 0);
                nextStarted = n.getOrderNo();
                break;
            }
        }
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("orderNo", o.getOrderNo());
        r.put("productName", o.getProductName());
        r.put("planStatus", o.getPlanStatus());
        r.put("planEndDt", o.getPlanEndDt());
        r.put("dataUsageMb", o.getDataUsageMb());
        r.put("dataTotalMb(끊김형 총량만)", total);
        r.put("watchedBySubscription", sub != null && o.getId().equals(sub.getLastOrderId()));
        r.put("지금 판단", StringUtils.defaultString(decide(o, p, now), "결제 안 함"));
        if (nextStarted != null) r.put("다음 요금제 시작", nextStarted + " (이제 자동충전은 이 주문을 지켜봄 → 다음 /dev/plan?sn= 은 이 주문)");
        return r;
    }

    /** 매시간 판단 + 재시도를 지금 바로 (D-3 알림 포함) */
    public Map<String, Object> devRunNow() {
        if (!tugeFake) throw new WifiException("dev 가짜 모드(wifi.tugeFake)에서만 쓸 수 있어요.");
        runHourly(true);
        runRetry();
        Map<String, Object> r = new LinkedHashMap<>();
        r.put("subscriptions", wifiMapper.adminSubscriptionList().stream().limit(10).map(s -> s.getId() + " " + s.getDeviceSn() + " " + s.getStatus()
            + " 결제" + s.getOrderCount() + "회 실패" + s.getFailCount() + (s.getNextRetryDt() != null ? " 재시도예약 " + s.getNextRetryDt() : "")).toArray());
        return r;
    }

    private void talk(WifiSubscriptionDto sub, String template, String... extra) {
        WifiMemberDto m = wifiMapper.findMemberById(sub.getMemberId());
        if (m == null || m.getTel() == null) return;
        WifiOrderDto first = wifiMapper.findOrderById(sub.getFirstOrderId());
        Map<String, String> params = WifiSmsSender.params("deviceSn", smsSender.deviceLabel(sub.getDeviceSn()),
            "productName", first == null ? "" : StringUtils.removeStart(first.getProductName(), "[자동충전] "));
        params.putAll(WifiSmsSender.params(extra));
        String sms;
        switch (template) {
            case WifiSmsSender.WF_AUTO_ON: sms = "[이심시티] 포켓와이파이 자동충전이 켜졌어요. 요금제가 끝나거나 데이터를 다 쓰기 전에 같은 요금제를 자동으로 결제·충전해요."; break;
            case WifiSmsSender.WF_AUTO_NOTICE: sms = "[이심시티] 포켓와이파이 요금제가 " + params.get("endDate") + "에 끝나요. 끝나기 하루 전 " + params.get("payAmount") + "원이 자동결제돼요."; break;
            case WifiSmsSender.WF_AUTO_FAIL: sms = "[이심시티] 포켓와이파이 자동충전 결제 실패(" + params.get("reason") + "). 카드를 확인해주세요. 1시간 동안 다시 시도하고, 안 되면 자동충전이 꺼져요."; break;
            default: sms = "[이심시티] 포켓와이파이 자동충전이 꺼졌어요 (" + params.get("reason") + ")."; break;
        }
        smsSender.talk(m.getTel(), template, params, sms);
    }
}
