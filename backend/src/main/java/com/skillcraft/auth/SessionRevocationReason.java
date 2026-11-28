package com.skillcraft.auth;

public enum SessionRevocationReason {
    LOGOUT,
    PASSWORD_CHANGED,
    PASSWORD_RESET,
    ACCOUNT_DEACTIVATED,
    TOKEN_REPLAY_DETECTED,
    ADMIN_REVOKED
}
