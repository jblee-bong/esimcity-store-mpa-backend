package com.naver.naverspabackend.service.shop;

import com.naver.naverspabackend.util.SourceUtil;
import com.naver.naverspabackend.dto.OrderDto;
import com.naver.naverspabackend.dto.ShopOrderDto;
import com.naver.naverspabackend.dto.WifiMemberDto;
import com.naver.naverspabackend.dto.WifiPointLogDto;
import com.naver.naverspabackend.exception.WifiException;
import com.naver.naverspabackend.mybatis.mapper.OrderMapper;
import com.naver.naverspabackend.mybatis.mapper.ShopMapper;
import com.naver.naverspabackend.mybatis.mapper.WifiMapper;
import com.naver.naverspabackend.service.payup.PayUpService;
import com.naver.naverspabackend.service.wifi.WifiAuthService;
import com.naver.naverspabackend.service.wifi.WifiSmsSender;
import java.io.UnsupportedEncodingException;
import java.math.BigDecimal;
import java.net.URLEncoder;
import java.security.SecureRandom;
import java.text.SimpleDateFormat;
import java.util.Calendar;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.apache.commons.lang3.math.NumberUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 자사몰 주문·결제 (CityFi WifiServiceImpl.createOrder/capturePayment 와 같은 흐름).
 * 회원·포인트는 CityFi 와 공유 (TB_WIFI_MEMBER). 금액은 항상 서버가 ShopPricing 으로 다시 계산.
 * 발급은 TB_ORDER(자사몰 스토어)로 넘겨 스마트스토어와 같은 NaverSmsTasklet 이 처리
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ShopOrderService {

    public static final String ORDER_PREFIX = "SH";
    private static final Pattern EMAIL = Pattern.compile("^[^@\\s]+@[^@\\s]+\\.[^@\\s]+$");
    private static final Pattern TEL = Pattern.compile("^01[016789]\\d{7,8}$");
    private static final SecureRandom RANDOM = new SecureRandom();

    private final ShopMapper shopMapper;
    private final WifiMapper wifiMapper;
    private final OrderMapper orderMapper;
    private final WifiSmsSender smsSender;
    private final ShopPricing pricing;
    private final PayUpService payUpService;
    private final ShopReviewService shopReviewService;

    /** 결제 열기 전까지 false (발급 연결 전에는 실제 결제를 받지 않음) */
    @Value("${shop.orderEnabled:false}")
    private boolean orderEnabled;

    @Value("${payup.feeRate:0.0198}")
    private double feeRate;

    @Value("${wifi.pointValidDays:365}")
    private int pointValidDays;

    @Value("${wifi.payupSdkUrl:https://standard.payup.co.kr/assets/js/payup_standard-1.0.js}")
    private String payupSdkUrl;

    /** 주문 만들기: code + skuId (+ days) → 서버가 가격 계산. 반환 orderNo, payRequired, payUrl */
    public Map<String, Object> createOrder(WifiMemberDto member, String code, long skuId, Integer days,
                                           String email, String tel, int usePoint) {
        if (!orderEnabled) throw new WifiException("결제는 곧 열려요. 조금만 기다려 주세요.");
        email = StringUtils.trimToEmpty(email);
        tel = StringUtils.trimToEmpty(tel).replaceAll("[^0-9]", "");
        if (tel.isEmpty()) tel = StringUtils.defaultString(member.getTel()); // 비우면 로그인한 번호로 받음
        if (email.length() > 200 || !EMAIL.matcher(email).matches()) throw new WifiException("QR 을 받을 이메일을 확인해 주세요.");
        if (!TEL.matcher(tel).matches()) throw new WifiException("QR 을 받을 휴대폰 번호를 확인해 주세요.");

        Map<String, Object> product = shopMapper.selectProduct(code);
        if (product == null) throw new WifiException("판매 중인 상품이 아닙니다.");
        List<Map<String, Object>> skus = shopMapper.selectSkus(code);
        Map<String, Object> sku = skus.stream().filter(s -> String.valueOf(skuId).equals(String.valueOf(s.get("skuId")))).findFirst().orElse(null);
        if (sku == null) throw new WifiException("판매 중인 옵션이 아닙니다.");

        ShopPricing.Rules rules = pricing.rules();
        Integer price;
        Integer issueDays = null;
        String daysLabel = "";
        if (ShopPricing.isPerDay(sku)) {
            if (days == null) throw new WifiException("사용 일수를 골라 주세요.");
            price = ShopPricing.priceForDays(sku, rules, days);
            if (price == null) throw new WifiException("사용 일수는 " + sku.get("minDays") + "~" + sku.get("maxDays") + "일 사이로 골라 주세요.");
            issueDays = days;
            daysLabel = " · " + days + "일";
        } else {
            price = ShopPricing.price(sku, rules);
            Object fixedDays = sku.get("esimProductDays");
            if (fixedDays != null && StringUtils.isNumeric(fixedDays.toString())) issueDays = Integer.parseInt(fixedDays.toString());
        }
        if (price == null || price <= 0) throw new WifiException("판매 중인 옵션이 아닙니다.");

        int point = Math.max(0, Math.min(usePoint, Math.min(member.getPointBalance(), price)));
        ShopOrderDto order = new ShopOrderDto();
        order.setOrderNo(ORDER_PREFIX + new SimpleDateFormat("yyMMddHHmmss").format(new Date()) + String.format("%06d", RANDOM.nextInt(1_000_000)));
        order.setMemberId(member.getId());
        order.setListingSkuId(((Number) sku.get("listingSkuId")).longValue());
        order.setSkuId(skuId);
        order.setProductCode(code);
        order.setProductName(StringUtils.abbreviate(product.get("name") + " / " + optionLabel(sku) + daysLabel, 300));
        order.setEsimType(String.valueOf(sku.get("esimType")));
        order.setEsimProductId(String.valueOf(sku.get("esimProductId")));
        order.setDays(issueDays);
        order.setTotalKrw(price);
        order.setPointUsed(point);
        order.setPayKrw(price - point);
        order.setEarnPoint(esimEarn(price - point, NumberUtils.toDouble(String.valueOf(shopReviewService.settings().get("ESEARN")), 1))); // 관리자 리뷰 관리 화면에서 바꿈, 없으면 1%
        order.setEmail(email);
        order.setTel(tel);
        return startPayment(order);
    }

    private static final Pattern ZIP = Pattern.compile("^\\d{5}$");

    /** 장비 주문: code + skuId(1대/2대/3대 묶음) + 배송지. 가격은 관리자가 정한 고정 가격 */
    public Map<String, Object> createDeviceOrder(WifiMemberDto member, String code, long skuId, String tel, Map<String, Object> ship, int usePoint) {
        if (!orderEnabled) throw new WifiException("결제는 곧 열려요. 조금만 기다려 주세요.");
        tel = StringUtils.trimToEmpty(tel).replaceAll("[^0-9]", "");
        if (tel.isEmpty()) tel = StringUtils.defaultString(member.getTel());
        if (!TEL.matcher(tel).matches()) throw new WifiException("알림 받을 휴대폰 번호를 확인해 주세요.");
        Map<String, Object> s = ship == null ? new HashMap<>() : ship;
        String shipName = StringUtils.trimToEmpty((String) s.get("name"));
        String shipTel = StringUtils.trimToEmpty((String) s.get("tel")).replaceAll("[^0-9]", "");
        String zip = StringUtils.trimToEmpty((String) s.get("zip"));
        String addr1 = StringUtils.trimToEmpty((String) s.get("addr1"));
        String addr2 = StringUtils.trimToEmpty((String) s.get("addr2"));
        String memo = StringUtils.trimToEmpty((String) s.get("memo"));
        if (shipName.isEmpty() || shipName.length() > 50) throw new WifiException("받는 분 이름을 확인해 주세요.");
        if (!shipTel.matches("^0\\d{8,10}$")) throw new WifiException("받는 분 연락처를 확인해 주세요.");
        if (!ZIP.matcher(zip).matches() || addr1.isEmpty() || addr1.length() > 200) throw new WifiException("배송 주소를 확인해 주세요.");
        if (addr2.length() > 200 || memo.length() > 200) throw new WifiException("상세 주소·배송 메모는 200자 이내로 적어 주세요.");

        Map<String, Object> product = shopMapper.selectDevice(code);
        if (product == null) throw new WifiException("판매 중인 상품이 아닙니다.");
        Map<String, Object> sku = shopMapper.selectDeviceSkus(code).stream()
            .filter(x -> String.valueOf(skuId).equals(String.valueOf(x.get("skuId")))).findFirst().orElse(null);
        if (sku == null) throw new WifiException("판매 중인 옵션이 아닙니다.");
        int units = ((Number) sku.get("unitCount")).intValue();
        Object stock = product.get("stock");
        if (stock != null && ((Number) stock).intValue() < units) throw new WifiException("재고가 부족해요. 다른 옵션을 골라 주세요.");
        int price = ((Number) sku.get("price")).intValue();
        if (price <= 0) throw new WifiException("판매 중인 옵션이 아닙니다.");

        int shipKrw = ((Number) product.get("shippingFee")).intValue(); // 상품마다 (관리자 장비 판매관리)
        int total = price + shipKrw;
        int point = Math.max(0, Math.min(usePoint, Math.min(member.getPointBalance(), total)));
        ShopOrderDto order = new ShopOrderDto();
        order.setOrderNo(ORDER_PREFIX + new SimpleDateFormat("yyMMddHHmmss").format(new Date()) + String.format("%06d", RANDOM.nextInt(1_000_000)));
        order.setMemberId(member.getId());
        order.setListingSkuId(((Number) sku.get("listingSkuId")).longValue());
        order.setSkuId(skuId);
        order.setProductCode(code);
        order.setProductType("DEVICE");
        order.setUnitCount(units);
        order.setProductName(StringUtils.abbreviate(product.get("name") + " / " + sku.get("optionName1"), 300));
        order.setTotalKrw(total);
        order.setShipKrw(shipKrw);
        order.setPointUsed(point);
        order.setPayKrw(total - point);
        order.setEarnPoint(((Number) sku.get("earnPoint")).intValue());
        order.setEmail("");
        order.setTel(tel);
        order.setShipName(shipName);
        order.setShipTel(shipTel);
        order.setShipZip(zip);
        order.setShipAddr1(addr1);
        order.setShipAddr2(addr2);
        order.setShipMemo(memo);
        order.setShipStatus("READY");
        return startPayment(order);
    }

    /** 주문 저장 → 포인트만이면 바로 결제 완료, 아니면 PayUp 결제창 주소 */
    private Map<String, Object> startPayment(ShopOrderDto order) {
        order.setPaymentStatus(order.getPayKrw() == 0 ? "POINT_ONLY" : "PAY_READY");
        order.setSource(SourceUtil.current());
        shopMapper.insertOrder(order);

        Map<String, Object> r = new HashMap<>();
        r.put("orderNo", order.getOrderNo());
        if (order.getPayKrw() == 0) {
            if (!deductPoint(order)) {
                shopMapper.changePaymentStatus(order.getId(), "POINT_ONLY", "PAY_FAILED", null);
                throw new WifiException("포인트 잔액이 부족합니다.");
            }
            paid(order);
            r.put("payRequired", false);
        } else {
            r.put("payRequired", true);
            // 같은 도메인 기준 (운영 nginx /api, 로컬 next rewrites /api → 백엔드)
            r.put("payUrl", "/api/external/shop/pay?orderNo=" + order.getOrderNo());
        }
        return r;
    }

    /** PayUp 결제창 화면 값 (wifi/pay 템플릿 재사용). 이미 결제됐거나 없는 주문이면 null */
    public Map<String, Object> payPageModel(String orderNo) {
        ShopOrderDto order = shopMapper.findOrderByNo(orderNo);
        if (order == null || !"PAY_READY".equals(order.getPaymentStatus())) return null;
        Map<String, Object> m = new HashMap<>(payUpService.getPayConfig());
        m.put("orderNumber", order.getOrderNo());
        m.put("itemName", order.getProductName());
        m.put("amount", order.getPayKrw());
        m.put("totalKrw", order.getTotalKrw());
        m.put("pointUsed", order.getPointUsed());
        m.put("userName", WifiAuthService.maskTel(order.getTel()));
        m.put("sdkUrl", payupSdkUrl);
        m.put("pageTitle", "DEVICE".equals(order.getProductType()) ? "결제하기 - 이심시티" : "결제하기 - 이심시티 eSIM");
        return m;
    }

    /** 자사몰 주문번호인지 (PayUp 콜백 분기용) */
    public boolean isShopOrder(String orderNo) {
        return orderNo != null && orderNo.startsWith(ORDER_PREFIX) && shopMapper.findOrderByNo(orderNo) != null;
    }

    /** PayUp 승인 콜백. 콜백 금액은 믿지 않고 DB 금액으로 승인 */
    public String capturePayment(String transactionId, String orderNo, String amount) {
        ShopOrderDto order = shopMapper.findOrderByNo(orderNo);
        if (order == null || !"PAY_READY".equals(order.getPaymentStatus())) return orderNo; // 중복 콜백
        int paidAmount;
        try {
            paidAmount = new BigDecimal(amount).intValueExact();
        } catch (Exception e) {
            paidAmount = -1;
        }
        if (paidAmount != order.getPayKrw()) {
            log.error("[SHOP] 결제금액 불일치 orderNo={} callback={} db={}", orderNo, amount, order.getPayKrw());
            shopMapper.changePaymentStatus(order.getId(), "PAY_READY", "PAY_FAILED", transactionId);
            return orderNo;
        }
        String confirm = payUpService.confirmPayment(transactionId, orderNo, String.valueOf(order.getPayKrw()));
        if (!"SUCCESS".equals(confirm)) {
            log.error("[SHOP] PG 승인 실패 orderNo={} result={}", orderNo, confirm);
            shopMapper.changePaymentStatus(order.getId(), "PAY_READY", "PAY_FAILED", transactionId);
            return orderNo;
        }
        if (shopMapper.changePaymentStatus(order.getId(), "PAY_READY", "PAID", transactionId) == 0) return orderNo;
        order.setPaymentStatus("PAID");
        order.setPgTransactionId(transactionId);
        if (order.getPointUsed() > 0 && !deductPoint(order)) {
            refund(order, "포인트 잔액 부족", false);
            return orderNo;
        }
        paid(order);
        return orderNo;
    }

    /**
     * 결제 완료 → TB_ORDER 에 자사몰 스토어(platform=shop) 주문으로 넣음.
     * 발급·QR·알림톡·메일은 스마트스토어와 같은 NaverSmsTasklet 이 처리하고, 결과는 syncIssue 가 가져옴
     */
    private void paid(ShopOrderDto order) {
        if ("DEVICE".equals(order.getProductType())) {
            devicePaid(order);
            return;
        }
        try {
            Long storeId = shopMapper.selectShopStoreId();
            Map<String, Object> t = shopMapper.selectIssueTemplate(order.getSkuId(), order.getEsimType());
            if (storeId == null || t == null) {
                refund(order, storeId == null ? "자사몰 스토어(TB_STORE platform=shop) 없음" : "발송 템플릿(MatchInfo) 없음 esimType=" + order.getEsimType());
                return;
            }
            String tel = order.getTel().replaceFirst("^(\\d{3})(\\d{3,4})(\\d{4})$", "$1-$2-$3");
            OrderDto o = new OrderDto();
            o.setStoreId(storeId);
            o.setOriginProductNo(((Number) t.get("originProductNo")).longValue());
            o.setOptionId(((Number) t.get("optionId")).longValue());
            o.setProductOrderId(order.getOrderNo());
            o.setOrderId(order.getOrderNo());
            o.setProductName(order.getProductName());
            o.setOrdererName("고객");
            o.setShippingName("고객");
            o.setOrdererTel(tel);
            o.setShippingTel1(tel);
            o.setShippingMemo(order.getEmail()); // 발급 배치는 배송메모에서 QR 받을 메일을 꺼냄 (스마트스토어 방식)
            o.setPaymentDate(new Date());
            o.setQuantity(1);
            o.setAllQuantity(1);
            o.setCancelQuantity(0);
            o.setUnitPrice(String.valueOf(order.getTotalKrw()));
            o.setTotalPaymentAmount(String.valueOf(order.getTotalKrw()));
            // 주문목록 정산가·순익용 (자사몰 주문 화면과 같은 식: 카드 결제액 - PG 수수료). 순익은 발급 배치가 원가 넣을 때 계산
            o.setExpectedSettlementAmount(String.valueOf(order.getPayKrw() - Math.round(order.getPayKrw() * feeRate)));
            o.setOrderingUseStatus(2); // 발주처리 불필요
            o.setSendStatus("0");
            orderMapper.insertOrder(o);
            OrderDto saved = orderMapper.selectOrderWithProductOrderIdAndOrderId(o);
            shopMapper.updateTbOrderEsim(saved.getId(), order.getEsimProductId(), order.getDays() == null ? null : String.valueOf(order.getDays()));
            shopMapper.setTbOrderId(order.getId(), saved.getId());
            log.info("[SHOP] 발급 요청 orderNo={} tbOrderId={}", order.getOrderNo(), saved.getId());
        } catch (Exception e) {
            log.error("[SHOP] 발급 요청 실패 orderNo={}", order.getOrderNo(), e);
            refund(order, "발급 요청 실패: " + e.getMessage());
        }
    }

    /** 장비 결제 완료: 재고 차감(모자라면 환불) → 구매 포인트 지급 → 관리자에게 발송 요청 알림 */
    private void devicePaid(ShopOrderDto order) {
        int units = order.getUnitCount() == null ? 1 : order.getUnitCount();
        if (shopMapper.takeStock(order.getProductCode(), units) == 0) {
            refund(order, "품절 (재고 부족)");
            shopMapper.setShipStatus(order.getId(), "READY", "CANCELED");
            return;
        }
        earn(order);
        smsSender.alertAdmin("SH_ADM_DEVICE_ORDER", WifiSmsSender.params("orderNo", order.getOrderNo(), "productName", order.getProductName()),
            "자사몰 장비 주문 " + order.getOrderNo() + " / " + StringUtils.abbreviate(order.getProductName(), 40) + " 발송해 주세요");
        log.info("[SHOP] 장비 결제 완료 orderNo={} units={} earn={}", order.getOrderNo(), units, order.getEarnPoint());
    }

    /** 구매 적립 포인트 지급 (장비: 결제 완료, eSIM: 발급 완료) */
    private void earn(ShopOrderDto order) {
        if (order.getEarnPoint() <= 0) return;
        wifiMapper.addPoint(order.getMemberId(), order.getEarnPoint());
        Calendar c = Calendar.getInstance();
        c.add(Calendar.DATE, pointValidDays);
        wifiMapper.extendPointExpire(order.getMemberId(), c.getTime());
        pointLog(order.getMemberId(), order.getEarnPoint(), "EARN", "구매 적립 " + order.getOrderNo());
        WifiMemberDto m = wifiMapper.findMemberById(order.getMemberId());
        String bal = WifiSmsSender.won(m == null ? 0 : m.getPointBalance());
        smsSender.talk(order.getTel(), WifiSmsSender.SH_EARN, WifiSmsSender.params("productName", order.getProductName(),
                "earnPoint", WifiSmsSender.won(order.getEarnPoint()), "balance", bal, "orderNo", order.getOrderNo()),
            "[이심시티] 구매 적립 " + WifiSmsSender.won(order.getEarnPoint()) + "P 들어왔어요. 보유 " + bal + "P");
    }

    /** eSIM 적립 포인트: 카드 결제액 × 적립률(%), 1P 미만 버림 */
    static int esimEarn(int payKrw, double percent) {
        return percent <= 0 ? 0 : (int) Math.floor(payKrw * percent / 100 + 1e-6);
    }

    private void pointLog(long memberId, int amount, String reason, String memo) {
        WifiPointLogDto pl = new WifiPointLogDto();
        pl.setMemberId(memberId);
        pl.setAmount(amount);
        pl.setReason(reason);
        pl.setMemo(memo);
        wifiMapper.insertPointLog(pl);
    }

    /** 관리자 발송: 송장 저장(고치기도 됨) + 손님에게 발송 알림 (처음 발송할 때만) */
    public void ship(String orderNo, String courier, String trackingNo) {
        ShopOrderDto o = shopMapper.findOrderByNo(orderNo);
        if (o == null || !"DEVICE".equals(o.getProductType())) throw new WifiException("장비 주문이 아닙니다.");
        String c = StringUtils.trimToEmpty(courier);
        String t = StringUtils.trimToEmpty(trackingNo).replaceAll("[^0-9A-Za-z-]", "");
        if (c.isEmpty() || c.length() > 30 || t.isEmpty() || t.length() > 50) throw new WifiException("택배사와 송장번호를 확인해 주세요.");
        if (shopMapper.shipOrder(orderNo, c, t) == 0) throw new WifiException("발송할 수 있는 상태가 아닙니다 (결제·배송 상태 확인).");
        if (!"SHIPPED".equals(o.getShipStatus())) {
            String link = "https://search.naver.com/search.naver?query=" + urlEncode(c + " " + t);
            smsSender.talk(o.getTel(), "SH_SHIPPED", WifiSmsSender.params("orderNo", orderNo, "productName", o.getProductName(),
                "courier", c, "trackingNo", t), // 알림톡 버튼은 주문 확인 화면(/shop/order/#{orderNo}), 문자에만 조회 링크
                "[이심시티] 주문하신 " + StringUtils.abbreviate(o.getProductName(), 30) + " 을(를) 보냈어요. " + c + " " + t + " 배송 조회: " + link);
        }
    }

    /** 장비 반품 입고: 재고 + 대수, 원가 0 (주문 목록). 불량·파손이라 못 팔면 누르지 않음 = 원가 손해로 남음 */
    @Transactional
    public void restock(String orderNo) {
        ShopOrderDto o = shopMapper.findOrderByNo(orderNo);
        if (o == null || shopMapper.markRestocked(orderNo) == 0) throw new WifiException("환불하고 발송했던 장비 주문만 반품 입고할 수 있어요 (이미 입고했으면 안 돼요).");
        shopMapper.returnStock(o.getProductCode(), o.getUnitCount() == null ? 1 : o.getUnitCount());
        log.info("[SHOP] 반품 입고 orderNo={} units={}", orderNo, o.getUnitCount());
    }

    public void deliver(String orderNo) {
        ShopOrderDto o = shopMapper.findOrderByNo(orderNo);
        if (o == null || shopMapper.setShipStatus(o.getId(), "SHIPPED", "DELIVERED") == 0) throw new WifiException("발송한 주문만 배송 완료로 바꿀 수 있어요.");
    }

    private static String urlEncode(String s) {
        try {
            return URLEncoder.encode(s, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw new IllegalStateException(e);
        }
    }

    enum Issue { WAIT, DONE, CHECK, REFUND }

    /**
     * TB_ORDER 발송 결과 → 자사몰 발급 상태. send_status 0 대기, 1 정상, 2 일부 실패, 3 실패.
     * 공급사에 요청이 나간 흔적(iccid·요청ID)이 있으면 돈이 나갔을 수 있어 자동 환불하지 않고 확인(CHECK)
     */
    static Issue decide(String sendStatus, String iccid, String requestId, long ageMin) {
        boolean issued = StringUtils.isNotBlank(iccid);
        boolean requested = issued || StringUtils.isNotBlank(requestId);
        if ("1".equals(sendStatus) || "2".equals(sendStatus)) return issued ? Issue.DONE : Issue.CHECK;
        if ("3".equals(sendStatus)) return requested ? Issue.CHECK : Issue.REFUND;
        if (ageMin > 300) return requested ? Issue.CHECK : Issue.REFUND; // 발급 배치는 결제 6시간 안 주문만 봄
        return Issue.WAIT;
    }

    @Scheduled(initialDelay = 90_000, fixedDelay = 60_000)
    public void syncIssue() {
        for (Map<String, Object> r : shopMapper.selectIssuingOrders()) {
            String orderNo = String.valueOf(r.get("orderNo"));
            try {
                Issue issue = decide((String) r.get("sendStatus"), (String) r.get("esimIccid"), (String) r.get("esimApiRequestId"),
                    ((Number) r.get("ageMin")).longValue());
                long id = ((Number) r.get("id")).longValue();
                if (issue == Issue.DONE) {
                    if (shopMapper.updateIssue(id, "DONE", null) > 0) earn(shopMapper.findOrderByNo(orderNo)); // 이미 DONE 이면 0 → 두 번 안 줌
                } else if (issue == Issue.CHECK) {
                    shopMapper.updateIssue(id, "CHECK", "발송 상태 " + r.get("sendStatus") + " · 관리자 확인 필요");
                    log.error("[SHOP] 발급 확인 필요 orderNo={} sendStatus={}", orderNo, r.get("sendStatus"));
                } else if (issue == Issue.REFUND) {
                    refund(shopMapper.findOrderByNo(orderNo), "eSIM 발급 실패 (sendStatus=" + r.get("sendStatus") + ")");
                }
            } catch (Exception e) {
                log.error("[SHOP] 발급 상태 확인 오류 orderNo={}", orderNo, e);
            }
        }
    }

    /** PG 환불 + 사용 포인트 복구 */
    void refund(ShopOrderDto order, String reason) {
        refund(order, reason, true);
    }

    /** pointDeducted=false: 포인트 차감 전에 실패한 경우 (돌려줄 포인트 없음) */
    void refund(ShopOrderDto order, String reason, boolean pointDeducted) {
        if (pointDeducted && order.getPointUsed() > 0) {
            wifiMapper.addPoint(order.getMemberId(), order.getPointUsed());
            WifiPointLogDto pl = new WifiPointLogDto();
            pl.setMemberId(order.getMemberId());
            pl.setAmount(order.getPointUsed());
            pl.setReason("REFUND");
            pl.setMemo("eSIM 환불 " + order.getOrderNo());
            wifiMapper.insertPointLog(pl);
        }
        boolean ok = order.getPgTransactionId() == null || "SUCCESS".equals(payUpService.cancelPayment(order.getPgTransactionId()));
        if (ok) {
            shopMapper.completeRefund(order.getId(), order.getPaymentStatus(), "REFUNDED", 0, 0, order.getPayKrw(),
                pointDeducted ? order.getPointUsed() : 0, StringUtils.abbreviate("자동 환불: " + reason, 500));
        } else {
            shopMapper.changePaymentStatus(order.getId(), order.getPaymentStatus(), "REFUND_FAILED", null);
        }
        shopMapper.updateIssue(order.getId(), "FAILED", StringUtils.abbreviate(reason, 500));
        log.error("[SHOP] 환불 orderNo={} ok={} reason={}", order.getOrderNo(), ok, reason);
        // eSIM 발급 실패로 결제가 취소됐을 때만 고객 안내 (장비 품절·취소 실패는 관리자가 확인)
        if (ok && !"DEVICE".equals(order.getProductType())) {
            int point = pointDeducted ? order.getPointUsed() : 0;
            smsSender.talk(order.getTel(), "SH_ISSUE_FAIL", WifiSmsSender.params("orderNo", order.getOrderNo(), "productName", order.getProductName(),
                "payAmount", WifiSmsSender.won(order.getPayKrw()), "usedPoint", WifiSmsSender.won(point)),
                "[이심시티] eSIM 발급 중 문제가 생겨 결제를 자동 취소했어요. 주문번호 " + order.getOrderNo() + ", 취소 " + WifiSmsSender.won(order.getPayKrw())
                    + "원" + (point > 0 ? ", 포인트 " + WifiSmsSender.won(point) + "P 복구" : "") + ". 카드 취소는 3~7영업일 걸릴 수 있어요.");
        }
    }

    public ShopOrderDto ownOrder(WifiMemberDto member, String orderNo) {
        ShopOrderDto o = shopMapper.findOrderByNo(orderNo);
        if (o == null || !o.getMemberId().equals(member.getId())) throw new WifiException("주문을 찾을 수 없습니다.");
        return o;
    }

    /** 손님 환불 신청 → 관리자가 사용 여부 확인 후 처리 (eSIM 공급사 취소는 관리자가 직접) */
    public void requestRefund(WifiMemberDto member, String orderNo, String reason) {
        ShopOrderDto o = ownOrder(member, orderNo);
        String r = StringUtils.abbreviate(StringUtils.trimToEmpty(reason), 500);
        if (r.isEmpty()) throw new WifiException("환불 사유를 입력해 주세요.");
        if (shopMapper.requestRefund(o.getId(), member.getId(), r) == 0) {
            throw new WifiException(o.getRefundStatus() != null ? "이미 환불 신청한 주문이에요." : "결제가 끝난 주문만 환불 신청할 수 있어요.");
        }
        smsSender.talk(o.getTel(), "SH_REFUND_REQ", WifiSmsSender.params("orderNo", orderNo, "productName", o.getProductName()),
            "[이심시티] eSIM 환불 신청이 접수되었어요. 사용 여부 확인 후 처리해 드릴게요. 주문번호 " + orderNo);
        smsSender.alertAdmin("SH_ADM_REFUND_REQ", WifiSmsSender.params("orderNo", orderNo, "reason", StringUtils.abbreviate(r, 100)),
            "자사몰 eSIM 환불 신청 " + orderNo + " / " + StringUtils.abbreviate(r, 60));
    }

    /** 관리자 환불: 금액(원)·포인트를 남은 만큼 안에서. 전액이면 PG 일반 취소, 아니면 부분 취소 */
    @Transactional
    public void processRefund(String orderNo, int refundKrw, int refundPoint, String memo, String adminId) {
        ShopOrderDto o = shopMapper.findOrderByNo(orderNo);
        if (o == null) throw new WifiException("주문이 없습니다.");
        String from = o.getPaymentStatus();
        if (!"PAID".equals(from) && !"POINT_ONLY".equals(from) && !"PARTIAL_REFUNDED".equals(from)) {
            throw new WifiException("환불할 수 있는 결제 상태가 아닙니다 (" + from + ")");
        }
        int leftKrw = o.getPayKrw() - o.getRefundKrw();
        int leftPoint = o.getPointUsed() - o.getRefundPoint();
        if (refundKrw < 0 || refundKrw > leftKrw) throw new WifiException("환불 금액은 0 ~ " + leftKrw + "원 사이로 입력해 주세요.");
        if (refundPoint < 0 || refundPoint > leftPoint) throw new WifiException("돌려줄 포인트는 0 ~ " + leftPoint + "P 사이로 입력해 주세요.");
        if (refundKrw == 0 && refundPoint == 0) throw new WifiException("환불 금액이나 포인트를 입력해 주세요.");

        String pgNote = "";
        if (refundKrw > 0) {
            boolean ok;
            if (o.getRefundKrw() == 0 && refundKrw == o.getPayKrw()) {
                ok = "SUCCESS".equals(payUpService.cancelPayment(o.getPgTransactionId()));
            } else {
                String partId = payUpService.partCancelPayment(o.getPgTransactionId(), refundKrw, "eSIM 부분환불");
                ok = partId != null;
                pgNote = ok ? " [부분취소 " + partId + "]" : "";
            }
            if (!ok) throw new WifiException("PG 취소 실패. PayUp 관리자에서 확인해 주세요.");
        }
        int totalKrw = o.getRefundKrw() + refundKrw;
        int totalPoint = o.getRefundPoint() + refundPoint;
        boolean full = totalKrw == o.getPayKrw() && totalPoint == o.getPointUsed();
        String note = StringUtils.abbreviate(StringUtils.trimToEmpty(memo) + pgNote + " (" + adminId + ")", 500);
        if (shopMapper.completeRefund(o.getId(), from, full ? "REFUNDED" : "PARTIAL_REFUNDED",
                o.getRefundKrw(), o.getRefundPoint(), totalKrw, totalPoint, note) == 0) {
            throw new WifiException("이미 처리된 주문입니다. 새로고침 후 확인해 주세요.");
        }
        if (refundPoint > 0) {
            wifiMapper.addPoint(o.getMemberId(), refundPoint);
            pointLog(o.getMemberId(), refundPoint, "REFUND", "환불 " + orderNo);
        }
        // 구매 적립 포인트는 환불한 비율만큼 회수 (잔액이 모자라면 남은 만큼만)
        int base = o.getPayKrw() + o.getPointUsed();
        boolean earned = "DEVICE".equals(o.getProductType()) || "DONE".equals(o.getIssueStatus()); // eSIM 은 발급 완료 때 지급됨
        int claw = base == 0 || !earned ? 0 : (int) ((long) o.getEarnPoint() * (refundKrw + refundPoint) / base);
        if (claw > 0) {
            WifiMemberDto m = wifiMapper.findMemberById(o.getMemberId());
            int take = Math.min(claw, m == null ? 0 : m.getPointBalance());
            if (take > 0 && wifiMapper.usePoint(o.getMemberId(), take) > 0) pointLog(o.getMemberId(), -take, "EARN_CANCEL", "환불로 적립 취소 " + orderNo);
        }
        if (full) shopReviewService.onFullRefund(o);
        if (full && "DEVICE".equals(o.getProductType()) && shopMapper.setShipStatus(o.getId(), "READY", "CANCELED") > 0) {
            shopMapper.returnStock(o.getProductCode(), o.getUnitCount() == null ? 1 : o.getUnitCount());
        }
        log.info("[SHOP] 환불 orderNo={} krw={} point={} by {}", orderNo, refundKrw, refundPoint, adminId);
        smsSender.talk(o.getTel(), "SH_REFUND_DONE", WifiSmsSender.params("orderNo", orderNo, "productName", o.getProductName(),
            "refundAmount", WifiSmsSender.won(refundKrw), "refundPoint", WifiSmsSender.won(refundPoint)),
            "[이심시티] 환불이 처리되었어요. 주문번호 " + orderNo + ", 환불 " + WifiSmsSender.won(refundKrw) + "원"
                + (refundPoint > 0 ? ", 포인트 " + WifiSmsSender.won(refundPoint) + "P 복구" : "") + ". 카드 환불은 3~7영업일 걸릴 수 있어요.");
    }

    public void rejectRefund(String orderNo, String memo, String adminId) {
        String m = StringUtils.trimToEmpty(memo);
        if (m.isEmpty()) throw new WifiException("거절 사유를 입력해 주세요.");
        if (shopMapper.rejectRefund(orderNo, StringUtils.abbreviate(m + " (" + adminId + ")", 500)) == 0) {
            throw new WifiException("환불 신청 중인 주문이 아닙니다.");
        }
        ShopOrderDto o = shopMapper.findOrderByNo(orderNo);
        String reason = StringUtils.abbreviate(m, 100); // 관리자 아이디는 빼고 사유만
        smsSender.talk(o.getTel(), "SH_REFUND_REJECT", WifiSmsSender.params("orderNo", orderNo, "productName", o.getProductName(), "reason", reason),
            "[이심시티] 환불 신청이 반려되었어요. 주문번호 " + orderNo + ", 사유: " + reason + ". 궁금한 점은 카카오톡으로 문의해 주세요.");
    }

    public List<ShopOrderDto> myOrders(WifiMemberDto member) {
        return shopMapper.selectMemberOrders(member.getId());
    }

    private boolean deductPoint(ShopOrderDto order) {
        if (order.getPointUsed() <= 0) return true;
        if (wifiMapper.usePoint(order.getMemberId(), order.getPointUsed()) == 0) return false;
        WifiPointLogDto pl = new WifiPointLogDto();
        pl.setMemberId(order.getMemberId());
        pl.setAmount(-order.getPointUsed());
        pl.setReason("USE");
        pl.setMemo("eSIM " + order.getOrderNo() + " " + StringUtils.abbreviate(order.getProductName(), 60));
        wifiMapper.insertPointLog(pl);
        return true;
    }

    static String optionLabel(Map<String, Object> s) {
        StringBuilder b = new StringBuilder();
        for (String k : new String[] {"optionName1", "optionName2", "optionName3", "optionName4"}) {
            Object v = s.get(k);
            if (v == null || ("optionName2".equals(k) && ShopPricing.isPerDay(s))) continue;
            if (b.length() > 0) b.append(' ');
            b.append(v);
        }
        return b.toString();
    }
}
