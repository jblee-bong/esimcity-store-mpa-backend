package com.naver.naverspabackend.dto;

import java.util.Date;
import lombok.Getter;
import lombok.Setter;

/** 포켓와이파이 자동충전 (TB_WIFI_SUBSCRIPTION) */
@Getter
@Setter
public class WifiSubscriptionDto {
    private Long id;
    private Long memberId;
    private String deviceSn;
    private String productCode;
    private int orderPeriod;
    private String status;          // READY/ACTIVE/CANCELED
    private Long firstOrderId;
    private Long lastOrderId;
    private String readyTid;
    private String billKey;
    private String billOrderNo;
    private String cardName;
    private int failCount;
    private Date nextRetryDt;
    private String retryReason;
    private String cancelReason;
    private Date registDt;
    private Date activeDt;
    private Date cancelDt;

    // 조회용
    private String memberTel;
    private String productName;
    private int orderCount;
}
