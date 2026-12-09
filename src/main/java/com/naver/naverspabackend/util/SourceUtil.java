package com.naver.naverspabackend.util;

import java.util.regex.Pattern;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

/** 유입 경로: 홈페이지가 첫 방문 때 심는 쿠키 esc_src (예: chatgpt, google_ads). 손님이 고칠 수 있는 값이라 모양만 맞으면 저장 */
public final class SourceUtil {

    public static final String COOKIE = "esc_src";
    private static final Pattern OK = Pattern.compile("^[a-z0-9._-]{1,40}$");

    private SourceUtil() {
    }

    /** 지금 요청의 유입 경로. 요청 밖(배치)이거나 없거나 이상한 값이면 null */
    public static String current() {
        ServletRequestAttributes attrs = (ServletRequestAttributes) RequestContextHolder.getRequestAttributes();
        return attrs == null ? null : of(attrs.getRequest());
    }

    static String of(HttpServletRequest req) {
        if (req.getCookies() == null) return null;
        for (Cookie c : req.getCookies()) {
            if (COOKIE.equals(c.getName())) return clean(c.getValue());
        }
        return null;
    }

    static String clean(String v) {
        return v != null && OK.matcher(v).matches() ? v : null;
    }
}
