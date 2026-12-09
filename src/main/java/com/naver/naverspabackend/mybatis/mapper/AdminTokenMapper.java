package com.naver.naverspabackend.mybatis.mapper;

import org.apache.ibatis.annotations.Param;

/** 관리자 refresh token 저장소 (토큰 원문 대신 SHA-256). 로그아웃·재발급 때 지워서 다시 못 쓰게 함 */
public interface AdminTokenMapper {

    int insert(@Param("email") String email, @Param("hash") String hash, @Param("expiresMs") long expiresMs);

    int deleteByHash(@Param("hash") String hash);

    int deleteByEmail(@Param("email") String email);

    int deleteExpired();
}
