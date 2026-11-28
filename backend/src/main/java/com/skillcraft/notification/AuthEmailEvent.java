package com.skillcraft.notification;

public record AuthEmailEvent(
        String recipientEmail,
        String subject,
        String body
) {
}
