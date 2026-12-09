package com.naver.naverspabackend.controller;

import javax.servlet.http.HttpServletRequest;
import com.naver.naverspabackend.service.auth.AdminTokenService;
import com.naver.naverspabackend.annotation.TokenUser;
import com.naver.naverspabackend.dto.TokenDto;
import com.naver.naverspabackend.dto.UserDto;
import com.naver.naverspabackend.dto.wrapper.TokenUserWrapper;
import com.naver.naverspabackend.response.ApiResult;
import com.naver.naverspabackend.service.auth.AuthBusinessLogic;
import javax.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthBusinessLogic authBusinessLogic;
    private final AdminTokenService adminTokenService;

    /** 로그인: 토큰은 HttpOnly 쿠키로만 줌 (응답 본문에는 사용자 정보만) */
    @PostMapping("/admin/login")
    public ApiResult<TokenUserWrapper> adminLogin(@RequestBody UserDto userDto, HttpServletResponse response) {
        TokenUserWrapper w = authBusinessLogic.adminLogin(userDto, response);
        adminTokenService.issue(response, w.getTokenDto(), w.getUserDto().getEmail());
        return ApiResult.succeed(new TokenUserWrapper(null, w.getUserDto()), null);
    }

    /** refresh 쿠키로 새 토큰 쿠키 발급 (옛 refresh 는 폐기) */
    @PostMapping("/reissue")
    public ApiResult<Void> reissue(HttpServletRequest request, HttpServletResponse response) {
        adminTokenService.rotate(request, response);
        return ApiResult.succeed(null, null);
    }

    /** 로그아웃: 이 기기 refresh 폐기 + 쿠키 삭제 */
    @PostMapping("/logout")
    public ApiResult<Void> logout(HttpServletRequest request, HttpServletResponse response) {
        adminTokenService.logout(request, response);
        return ApiResult.succeed(null, null);
    }

    @PostMapping("/signup")
    public ApiResult<Void> signup(@RequestBody UserDto userDto) {
        authBusinessLogic.createMember(userDto);
        return ApiResult.succeed(null, "사용자 가입에 성공하였습니다.", null);
    }


}
