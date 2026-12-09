-- 관리자 로그인 refresh token 저장 (2026-12-03). 백엔드 배포 전에 실행
-- 토큰 원문은 저장하지 않고 SHA-256 만. 로그아웃·재발급하면 지워져서 옛 토큰은 다시 못 씀
CREATE TABLE IF NOT EXISTS TB_ADMIN_REFRESH_TOKEN (
    id          BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_email  VARCHAR(200) NOT NULL,
    token_hash  CHAR(64)     NOT NULL,
    expires_dt  DATETIME     NOT NULL,
    regist_dt   DATETIME     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE KEY uk_admin_refresh_hash (token_hash),
    KEY idx_admin_refresh_email (user_email)
) COMMENT '관리자 refresh token (해시)';
