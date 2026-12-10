package com.naver.naverspabackend.service.payup;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;

/**
 * PayUp 자동결제(NICE 빌링) - 규격서 PU-DM-10-0114 v1.1.0.
 * 카드번호는 받지도 저장하지도 않음. 빌링키(billKey)로만 결제.
 * 모든 응답은 PayUp 원본 Map (responseCode "0000" = 성공). 통신 실패면 responseCode "NETWORK".
 */
@Slf4j
@Service
public class PayUpBilling {

    public static final String OK = "0000";

    @Value("${payup.billing.baseUrl:}")
    private String baseUrl;
    @Value("${payup.billing.merchantId:}")
    private String merchantId;
    @Value("${payup.billing.apiCertKey:}")
    private String apiCertKey;

    private final RestTemplate rest = new RestTemplate(timeouts());

    /** 결제사가 멈춰도 배치(스케줄러 스레드 1개)가 같이 멈추지 않게 */
    private static SimpleClientHttpRequestFactory timeouts() {
        SimpleClientHttpRequestFactory f = new SimpleClientHttpRequestFactory();
        f.setConnectTimeout(5_000);
        f.setReadTimeout(30_000);
        return f;
    }

    /** 설정이 없으면 자동충전 기능 꺼짐 */
    public boolean isConfigured() {
        return StringUtils.isNoneBlank(baseUrl, merchantId, apiCertKey);
    }

    /** 3.2 카드등록 준비 → NICE 카드등록 창에 넣을 값 (MID, Moid, SignData ...). userAgent: PC / MW */
    public Map<String, Object> ready(String orderNumber, int amount, String itemName, String userName, String tel, String userAgent, String returnUrl) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("orderNumber", orderNumber);
        b.put("type", "HPP");
        b.put("amount", String.valueOf(amount));
        b.put("itemName", StringUtils.abbreviate(itemName, 100));
        b.put("userName", StringUtils.abbreviate(userName, 50));
        b.put("userAgent", userAgent);
        if (tel != null) b.put("userNumber", tel);
        b.put("returnUrl", returnUrl);
        b.put("signature", sha256(merchantId + "|" + orderNumber + "|" + apiCertKey));
        return call("ready", "/ab/api/payment/" + merchantId + "/ready", b);
    }

    /** 3.4 빌링키 발급 (카드등록 창에서 돌아온 값으로). 성공이면 billKey, cardName */
    public Map<String, Object> cert(String authResultCode, String tid, String authToken, String moid) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("AuthResultCode", authResultCode);
        b.put("TID", tid);
        b.put("AuthToken", authToken);
        b.put("Moid", moid);
        return call("cert", "/ab/api/payment/" + merchantId + "/cert", b);
    }

    /** 4.2 빌링키 결제. 성공이면 transactionId */
    public Map<String, Object> pay(String billKey, String orderNumber, int amount, String itemName, String userName, String tel) {
        String ts = LocalDateTime.now(ZoneId.of("Asia/Seoul")).format(DateTimeFormatter.ofPattern("yyyyMMddHHmmss"));
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("billKey", billKey);
        b.put("orderNumber", orderNumber);
        b.put("amount", String.valueOf(amount));
        b.put("itemName", StringUtils.abbreviate(itemName, 100));
        b.put("userName", StringUtils.abbreviate(userName, 20));
        if (tel != null) b.put("mobileNumber", tel);
        b.put("kakaoSend", "N"); // 충전 완료 알림톡은 우리가 보냄
        b.put("timestamp", ts);
        b.put("signature", sha256(merchantId + "|" + orderNumber + "|" + amount + "|" + apiCertKey + "|" + ts));
        return call("pay", "/ab/api/payment/" + merchantId + "/pay", b);
    }

    /** 4.3 전액 취소 (부분취소 없음). 성공이면 "SUCCESS", 아니면 응답코드/메시지 */
    public String cancel(String transactionId, String reason) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("transactionId", transactionId);
        b.put("cancelReason", StringUtils.abbreviate(StringUtils.defaultIfBlank(reason, "고객 요청"), 20));
        b.put("signature", sha256(merchantId + "|" + transactionId + "|" + apiCertKey));
        Map<String, Object> r = call("cancel", "/v2/api/payment/" + merchantId + "/cancel2", b);
        return OK.equals(r.get("responseCode")) ? "SUCCESS" : r.get("responseCode") + " " + r.get("responseMsg");
    }

    /** 3.5 빌링키 삭제. orderNumber 는 발급 때 주문번호 */
    public boolean delete(String billKey, String orderNumber) {
        Map<String, Object> b = new LinkedHashMap<>();
        b.put("billKey", billKey);
        b.put("orderNumber", orderNumber);
        b.put("kakaoSend", "N");
        return OK.equals(call("del", "/ab/api/payment/" + merchantId + "/del", b).get("responseCode"));
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> call(String name, String path, Map<String, Object> body) {
        try {
            HttpHeaders h = new HttpHeaders();
            h.setContentType(new MediaType("application", "json", StandardCharsets.UTF_8));
            Map<String, Object> r = rest.postForObject(baseUrl + path, new HttpEntity<>(body, h), Map.class);
            if (r == null) r = new HashMap<>();
            log.info("[PAYUP-BILL] {} order={} code={} msg={}", name, body.getOrDefault("orderNumber", body.get("Moid")), r.get("responseCode"), r.get("responseMsg"));
            return r;
        } catch (Exception e) {
            log.error("[PAYUP-BILL] {} 통신 실패: {}", name, e.getMessage());
            Map<String, Object> r = new HashMap<>();
            r.put("responseCode", "NETWORK");
            r.put("responseMsg", "결제사 연결 실패");
            return r;
        }
    }

    static String sha256(String s) {
        try {
            StringBuilder b = new StringBuilder();
            for (byte x : MessageDigest.getInstance("SHA-256").digest(s.replace(" ", "").getBytes(StandardCharsets.UTF_8))) b.append(String.format("%02x", x));
            return b.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
