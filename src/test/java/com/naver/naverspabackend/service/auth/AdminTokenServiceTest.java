package com.naver.naverspabackend.service.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.naver.naverspabackend.dto.TokenDto;
import com.naver.naverspabackend.exception.CustomException;
import com.naver.naverspabackend.mybatis.mapper.AdminTokenMapper;
import com.naver.naverspabackend.security.token.TokenProvider;
import java.util.Base64;
import java.util.Collections;
import java.util.List;
import javax.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.util.ReflectionTestUtils;

class AdminTokenServiceTest {

    private TokenProvider tokenProvider;
    private AdminTokenMapper mapper;
    private AdminTokenService service;
    private TokenDto token;

    @BeforeEach
    void setUp() {
        tokenProvider = new TokenProvider(Base64.getEncoder().encodeToString(new byte[64]));
        mapper = mock(AdminTokenMapper.class);
        service = new AdminTokenService(tokenProvider, mapper);
        ReflectionTestUtils.setField(service, "cookieSecure", true);
        token = tokenProvider.generateTokenDto(new UsernamePasswordAuthenticationToken("admin@test", "",
            Collections.singletonList(new SimpleGrantedAuthority("ROLE_ADMIN"))));
    }

    private MockHttpServletRequest withRefresh(String refresh) {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setCookies(new Cookie(AdminTokenService.REFRESH_COOKIE, refresh));
        return req;
    }

    @Test
    void issueSetsHttpOnlyStrictCookiesAndStoresHashNotToken() {
        MockHttpServletResponse res = new MockHttpServletResponse();
        service.issue(res, token, "admin@test");
        List<String> cookies = res.getHeaders("Set-Cookie");
        assertEquals(3, cookies.size());
        assertTrue(cookies.stream().filter(c -> c.startsWith("ADMIN_AT=") || c.startsWith("ADMIN_RT="))
            .allMatch(c -> c.contains("HttpOnly") && c.contains("SameSite=Strict") && c.contains("Secure")));
        String flag = cookies.stream().filter(c -> c.startsWith("ADMIN_LOGIN=")).findFirst().get();
        assertFalse(flag.contains("HttpOnly"));
        assertTrue(flag.contains("SameSite=Lax"));
        verify(mapper).insert(eq("admin@test"), eq(AdminTokenService.sha256(token.getRefreshToken())), anyLong());
    }

    @Test
    void refreshTokenIsMarkedAndAccessIsNot() {
        assertTrue(tokenProvider.isRefreshToken(token.getRefreshToken()));
        assertFalse(tokenProvider.isRefreshToken(token.getAccessToken()));
    }

    @Test
    void rotateDeletesOldAndIssuesNew() {
        when(mapper.deleteByHash(AdminTokenService.sha256(token.getRefreshToken()))).thenReturn(1);
        MockHttpServletResponse res = new MockHttpServletResponse();
        assertEquals("admin@test", service.rotate(withRefresh(token.getRefreshToken()), res));
        verify(mapper).insert(eq("admin@test"), anyString(), anyLong());
        assertTrue(res.getHeaders("Set-Cookie").stream().anyMatch(c -> c.startsWith("ADMIN_RT=ey")));
    }

    @Test
    void reusedRefreshLogsOutEverywhere() {
        when(mapper.deleteByHash(anyString())).thenReturn(0); // 이미 쓰였거나 로그아웃됨
        assertThrows(CustomException.class, () -> service.rotate(withRefresh(token.getRefreshToken()), new MockHttpServletResponse()));
        verify(mapper).deleteByEmail("admin@test");
        verify(mapper, never()).insert(anyString(), anyString(), anyLong());
    }

    @Test
    void accessTokenCannotBeUsedAsRefresh() {
        assertThrows(CustomException.class, () -> service.rotate(withRefresh(token.getAccessToken()), new MockHttpServletResponse()));
        verify(mapper, never()).deleteByHash(anyString());
    }

    @Test
    void forgedRefreshRejected() {
        assertThrows(CustomException.class, () -> service.rotate(withRefresh(token.getRefreshToken() + "x"), new MockHttpServletResponse()));
        verify(mapper, never()).insert(anyString(), anyString(), anyLong());
    }
}
