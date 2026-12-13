package com.skillcraft.config;

import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;

/**
 * Forwards client-side React Router routes to the bundled SPA index.html when deployed
 * as a single full-stack container (no impact on /api/** endpoints or local Vite dev server).
 */
@Controller
public class SpaForwardController {

    @GetMapping({
            "/explore",
            "/courses/{courseId}",
            "/login",
            "/register",
            "/register/instructor",
            "/verify-email",
            "/verify-email-change",
            "/forgot-password",
            "/reset-password",
            "/student",
            "/student/{path}",
            "/learn/{courseId}",
            "/learn/{courseId}/final-boss",
            "/instructor",
            "/instructor/{path}",
            "/instructor/courses/{courseId}/versions/{versionId}",
            "/instructor/courses/{courseId}/students",
            "/instructor/courses/{courseId}/enrollments/{enrollmentId}/grades",
            "/admin",
            "/admin/{path}"
    })
    public String forwardToSpa() {
        return "forward:/index.html";
    }
}
