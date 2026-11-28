package com.skillcraft.course;

import com.skillcraft.exception.DomainExceptions;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;
import org.springframework.stereotype.Component;

/**
 * Strict allowlist parser for external lesson video URLs (YouTube and Vimeo only per P3-C5).
 */
@Component
public class ExternalVideoUrlParser {

    private static final Set<String> YOUTUBE_HOSTS = Set.of(
            "youtube.com",
            "www.youtube.com",
            "m.youtube.com",
            "music.youtube.com",
            "www.youtube-nocookie.com",
            "youtube-nocookie.com"
    );

    private static final Set<String> YOUTUBE_SHORT_HOSTS = Set.of(
            "youtu.be",
            "www.youtu.be"
    );

    private static final Set<String> VIMEO_HOSTS = Set.of(
            "vimeo.com",
            "www.vimeo.com"
    );

    private static final Pattern YOUTUBE_ID_PATTERN = Pattern.compile("^[A-Za-z0-9_-]{11}$");
    private static final Pattern VIMEO_ID_PATTERN = Pattern.compile("^[0-9]{1,20}$");

    public ParsedExternalVideo parse(String rawUrl) {
        if (rawUrl == null || rawUrl.isBlank()) {
            throw DomainExceptions.badRequest("EXTERNAL_VIDEO_URL_REQUIRED", "External video URL is required.");
        }

        URI uri;
        try {
            uri = URI.create(rawUrl.trim());
        } catch (IllegalArgumentException ex) {
            throw DomainExceptions.badRequest("INVALID_EXTERNAL_VIDEO_URL", "Invalid external video URL format.");
        }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!"https".equals(scheme)) {
            throw DomainExceptions.badRequest(
                    "INVALID_EXTERNAL_VIDEO_URL",
                    "Only HTTPS YouTube and Vimeo video URLs are supported."
            );
        }

        String host = uri.getHost() == null ? "" : uri.getHost().toLowerCase(Locale.ROOT);
        String path = uri.getPath() == null ? "" : uri.getPath();

        if (YOUTUBE_SHORT_HOSTS.contains(host)) {
            String videoId = firstPathSegment(path);
            return buildYoutube(videoId);
        }

        if (YOUTUBE_HOSTS.contains(host)) {
            String videoId = extractYoutubeId(path, uri.getRawQuery());
            return buildYoutube(videoId);
        }

        if (VIMEO_HOSTS.contains(host)) {
            String videoId = extractVimeoIdFromMainHost(path);
            return buildVimeo(videoId);
        }

        if ("player.vimeo.com".equals(host)) {
            String videoId = extractVimeoIdFromPlayerHost(path);
            return buildVimeo(videoId);
        }

        throw DomainExceptions.badRequest(
                "UNSUPPORTED_VIDEO_PROVIDER",
                "Only YouTube and Vimeo external video links are supported."
        );
    }

    private ParsedExternalVideo buildYoutube(String videoId) {
        if (videoId == null || !YOUTUBE_ID_PATTERN.matcher(videoId).matches()) {
            throw DomainExceptions.badRequest(
                    "INVALID_EXTERNAL_VIDEO_URL",
                    "Could not extract a valid YouTube video ID from the provided URL."
            );
        }
        String embedUrl = "https://www.youtube-nocookie.com/embed/" + videoId;
        return new ParsedExternalVideo(ExternalVideoProvider.YOUTUBE, videoId, embedUrl);
    }

    private ParsedExternalVideo buildVimeo(String videoId) {
        if (videoId == null || !VIMEO_ID_PATTERN.matcher(videoId).matches()) {
            throw DomainExceptions.badRequest(
                    "INVALID_EXTERNAL_VIDEO_URL",
                    "Could not extract a valid Vimeo video ID from the provided URL."
            );
        }
        String embedUrl = "https://player.vimeo.com/video/" + videoId;
        return new ParsedExternalVideo(ExternalVideoProvider.VIMEO, videoId, embedUrl);
    }

    private static String extractYoutubeId(String path, String rawQuery) {
        String normalizedPath = path.startsWith("/") ? path.substring(1) : path;
        if ("watch".equals(normalizedPath) || normalizedPath.startsWith("watch/")) {
            return extractQueryParam(rawQuery, "v");
        }
        String[] segments = splitNonEmpty(normalizedPath);
        if (segments.length >= 2 && ("embed".equals(segments[0]) || "shorts".equals(segments[0]) || "live".equals(segments[0]))) {
            return segments[1];
        }
        return null;
    }

    private static String extractVimeoIdFromMainHost(String path) {
        String[] segments = splitNonEmpty(path);
        if (segments.length == 0) {
            return null;
        }
        if (VIMEO_ID_PATTERN.matcher(segments[0]).matches()) {
            return segments[0];
        }
        // Handle /channels/{name}/{id} or /groups/{name}/videos/{id} or /video/{id}
        String last = segments[segments.length - 1];
        if (VIMEO_ID_PATTERN.matcher(last).matches()) {
            return last;
        }
        return null;
    }

    private static String extractVimeoIdFromPlayerHost(String path) {
        String[] segments = splitNonEmpty(path);
        if (segments.length >= 2 && "video".equals(segments[0])) {
            return segments[1];
        }
        return null;
    }

    private static String firstPathSegment(String path) {
        String[] segments = splitNonEmpty(path);
        return segments.length > 0 ? segments[0] : null;
    }

    private static String[] splitNonEmpty(String path) {
        String cleaned = path.startsWith("/") ? path.substring(1) : path;
        if (cleaned.isEmpty()) {
            return new String[0];
        }
        return cleaned.split("/");
    }

    private static String extractQueryParam(String rawQuery, String key) {
        if (rawQuery == null || rawQuery.isBlank()) {
            return null;
        }
        for (String pair : rawQuery.split("&")) {
            int eq = pair.indexOf('=');
            if (eq > 0) {
                String name = URLDecoder.decode(pair.substring(0, eq), StandardCharsets.UTF_8);
                if (key.equals(name)) {
                    return URLDecoder.decode(pair.substring(eq + 1), StandardCharsets.UTF_8);
                }
            }
        }
        return null;
    }

    public record ParsedExternalVideo(
            ExternalVideoProvider provider,
            String videoId,
            String embedUrl
    ) {
    }
}
