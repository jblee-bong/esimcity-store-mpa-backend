package com.naver.naverspabackend.dto;

import java.util.Date;
import lombok.Data;

/** 자사몰 주문 (TB_SHOP_ORDER) */
@Data
public class ShopOrderDto {
    private Long id;
    private String orderNo;
    private Long memberId;
    private Long listingSkuId;
    private Long skuId;
    private String productCode;
    private String productType = "ESIM"; // ESIM / DEVICE
    private Integer unitCount;
    private String productName;
    private String esimType;
    private String esimProductId;
    private Integer days;
    private int totalKrw; // 상품 + 배송비
    private int shipKrw; // 장비 배송비 (eSIM 0)
    private int pointUsed;
    private int payKrw;
    private int earnPoint;
    private String email;
    private String tel;
    private String shipName;
    private String shipTel;
    private String shipZip;
    private String shipAddr1;
    private String shipAddr2;
    private String shipMemo;
    private String shipStatus;   // READY / SHIPPED / DELIVERED / CANCELED
    private String courier;
    private String trackingNo;
    private Date shippedDt;
    private String paymentStatus;
    private String pgTransactionId;
    private String issueStatus;
    private String issueError;
    private String source;         // 주문 유입 경로 (SourceUtil)
    private Date registDt;
    private Date paidDt;
    private String refundStatus;   // REQUESTED / DONE / REJECTED
    private String refundReason;
    private int refundKrw;
    private int refundPoint;
}
