package com.naver.naverspabackend.service.payup;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;

/** 규격서 PU-DM-10-0114 의 서명 예시값 */
class PayUpBillingTest {

    @Test
    void signatureMatchesSpecSamples() {
        assertEquals("f6cb4021281ab4f788f737cf44c97c4063fabe577ac4e2b0926364dc169a0720",
            PayUpBilling.sha256("tester|ZP2017090911|25bcd7a82f5b4058818462cc7715964c"));
        assertEquals("d186b8fedccffd291e0619fbf8b247c3f283e3769571eb57b68a50b46af23b75",
            PayUpBilling.sha256("tester|ZP2017090911|1004|25bcd7a82f5b4058818462cc7715964c|20170910132060"));
        assertEquals("db890c12b64c1e1de7127c0c07489fe18859139413acdac420a6f548ba518a3a",
            PayUpBilling.sha256("tester|20170912142746ST0020|25bcd7a82f5b4058818462cc7715964c"));
    }
}
