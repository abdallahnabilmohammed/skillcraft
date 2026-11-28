package com.skillcraft.exception;

import org.springframework.http.HttpStatus;

public final class DomainExceptions {

    private DomainExceptions() {
    }

    public static SkillCraftException badRequest(String code, String message) {
        return new SkillCraftException(HttpStatus.BAD_REQUEST, code, message);
    }

    public static SkillCraftException unauthorized(String code, String message) {
        return new SkillCraftException(HttpStatus.UNAUTHORIZED, code, message);
    }

    public static SkillCraftException forbidden(String code, String message) {
        return new SkillCraftException(HttpStatus.FORBIDDEN, code, message);
    }

    public static SkillCraftException notFound(String code, String message) {
        return new SkillCraftException(HttpStatus.NOT_FOUND, code, message);
    }

    public static SkillCraftException conflict(String code, String message) {
        return new SkillCraftException(HttpStatus.CONFLICT, code, message);
    }

    public static SkillCraftException locked(String code, String message) {
        return new SkillCraftException(HttpStatus.LOCKED, code, message);
    }

    public static SkillCraftException tooManyRequests(String code, String message) {
        return new SkillCraftException(HttpStatus.TOO_MANY_REQUESTS, code, message);
    }
}
