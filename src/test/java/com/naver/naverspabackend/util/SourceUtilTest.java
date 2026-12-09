package com.naver.naverspabackend.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import org.junit.jupiter.api.Test;

class SourceUtilTest {

    @Test
    void clean() {
        assertEquals("chatgpt", SourceUtil.clean("chatgpt"));
        assertEquals("google_ads", SourceUtil.clean("google_ads"));
        assertEquals("m.blog.naver.com", SourceUtil.clean("m.blog.naver.com"));
        assertNull(SourceUtil.clean(null));
        assertNull(SourceUtil.clean(""));
        assertNull(SourceUtil.clean("<script>"));
        assertNull(SourceUtil.clean("Google")); // 대문자는 홈페이지가 안 만듦
        assertNull(SourceUtil.clean("a".repeat(41)));
    }
}
