package com.naver.naverspabackend.service.auth;

import com.naver.naverspabackend.dto.TokenDto;
import com.naver.naverspabackend.exception.CustomException;
import com.naver.naverspabackend.mybatis.mapper.AdminTokenMapper;
import com.naver.naverspabackend.response.model.ResponseCode;
import com.naver.naverspabackend.security.token.TokenProvider;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import javax.servlet.http.Cookie;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.log4j.Log4j2;
import org.apache.commons.lang3.StringUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 관리자 로그인 토큰을 쿠키로 주고받음.
 * - ADMIN_AT: access token (HttpOnly, 1시간. 만료되면 브라우저가 지움)
 * - ADMIN_RT: refresh token (HttpOnly, 3일. DB 에 해시 저장, 재발급할 때마다 새 것으로 바꾸고 옛 것은 지움)
 * - ADMIN_LOGIN: 자바스크립트가 읽는 표시 (access 만료 시각 ms). 토큰 아님. 화면 이동·미리 재발급용
 * SameSite=Strict 라서 다른 사이트에서 보낸 요청에는 쿠키가 안 붙음 (CSRF 방지)
 */
@Service
@Log4j2
@RequiredArgsConstructor
public class AdminTokenService {

    public static final String ACCESS_COOKIE = "ADMIN_AT";
    public static final String REFRESH_COOKIE = "ADMIN_RT";
    public static final String LOGIN_COOKIE = "ADMIN_LOGIN";

    private final TokenProvider tokenProvider;
    private final AdminTokenMapper adminTokenMapper;

    @Value("${wifi.cookieSecure:true}")
    private boolean cookieSecure;

    /** 로그인·재발급 후: refresh 해시 저장 + 쿠키 3개 */
    public void issue(HttpServletResponse res, TokenDto token, String email) {
        long now = System.currentTimeMillis();
        adminTokenMapper.deleteExpired();
        adminTokenMapper.insert(email, sha256(token.getRefreshToken()), now + TokenProvider.REFRESH_TOKEN_EXPIRE_TIME);
        Duration access = Duration.ofMillis(TokenProvider.ACCESS_TOKEN_EXPIRE_TIME);
        Duration refresh = Duration.ofMillis(TokenProvider.REFRESH_TOKEN_EXPIRE_TIME);
        setCookie(res, ACCESS_COOKIE, token.getAccessToken(), access, true);
        setCookie(res, REFRESH_COOKIE, token.getRefreshToken(), refresh, true);
        setCookie(res, LOGIN_COOKIE, String.valueOf(token.getAccessTokenExpiresIn()), refresh, false);
    }

    /** refresh 쿠키로 새 토큰 발급. 옛 refresh 는 지움 (한 번만 씀). 이미 지워진 refresh 가 오면 도난으로 보고 그 사람 토큰 전부 지움 */
    @Transactional
    public String rotate(HttpServletRequest req, HttpServletResponse res) {
        String refresh = cookie(req, REFRESH_COOKIE);
        if (StringUtils.isBlank(refresh)) {
            clear(res);
            throw new CustomException(ResponseCode.UNAUTHORIZED);
        }
        try {
            tokenProvider.validateToken(refresh); // 서명·만료 (실패하면 CustomException)
        } catch (CustomException e) {
            clear(res);
            throw e;
        }
        if (!tokenProvider.isRefreshToken(refresh)) {
            clear(res);
            throw new CustomException(ResponseCode.UNAUTHORIZED);
        }
        Authentication auth = tokenProvider.getAuthentication(refresh);
        if (adminTokenMapper.deleteByHash(sha256(refresh)) == 0) {
            log.warn("[ADMIN] 이미 쓰였거나 로그아웃된 refresh token 재사용 → {} 의 로그인 전부 해제", auth.getName());
            adminTokenMapper.deleteByEmail(auth.getName());
            clear(res);
            throw new CustomException(ResponseCode.UNAUTHORIZED);
        }
        issue(res, tokenProvider.generateTokenDto(auth), auth.getName());
        return auth.getName();
    }

    /** 로그아웃: 이 기기의 refresh 지우고 쿠키 삭제 */
    public void logout(HttpServletRequest req, HttpServletResponse res) {
        String refresh = cookie(req, REFRESH_COOKIE);
        if (StringUtils.isNotBlank(refresh)) adminTokenMapper.deleteByHash(sha256(refresh));
        clear(res);
    }

    public static String cookie(HttpServletRequest req, String name) {
        if (req.getCookies() == null) return null;
        for (Cookie c : req.getCookies()) if (name.equals(c.getName())) return c.getValue();
        return null;
    }

    private void clear(HttpServletResponse res) {
        setCookie(res, ACCESS_COOKIE, "", Duration.ZERO, true);
        setCookie(res, REFRESH_COOKIE, "", Duration.ZERO, true);
        setCookie(res, LOGIN_COOKIE, "", Duration.ZERO, false);
    }

    private void setCookie(HttpServletResponse res, String name, String value, Duration maxAge, boolean httpOnly) {
        // 토큰(HttpOnly)은 Strict. 표시 쿠키는 Lax: 카톡·메일 링크로 들어와도 로그인 상태로 보이게 (토큰 아님)
        ResponseCookie c = ResponseCookie.from(name, value)
            .httpOnly(httpOnly).secure(cookieSecure).sameSite(httpOnly ? "Strict" : "Lax").path("/").maxAge(maxAge).build();
        res.addHeader(HttpHeaders.SET_COOKIE, c.toString());
    }

    static String sha256(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(64);
            for (byte b : d) sb.append(String.format("%02x", b));
            return sb.toString();
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
