package com.skillcraft.course;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.skillcraft.exception.SkillCraftException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ExternalVideoUrlParserTest {

    private final ExternalVideoUrlParser parser = new ExternalVideoUrlParser();

    @ParameterizedTest
    @ValueSource(strings = {
            "https://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtube.com/watch?v=dQw4w9WgXcQ&t=42s",
            "https://m.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://youtu.be/dQw4w9WgXcQ",
            "https://www.youtube.com/embed/dQw4w9WgXcQ",
            "https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ",
            "https://www.youtube.com/shorts/dQw4w9WgXcQ"
    })
    void parsesValidYoutubeUrlsToCanonicalNocookieEmbed(String url) {
        ExternalVideoUrlParser.ParsedExternalVideo parsed = parser.parse(url);
        assertThat(parsed.provider()).isEqualTo(ExternalVideoProvider.YOUTUBE);
        assertThat(parsed.videoId()).isEqualTo("dQw4w9WgXcQ");
        assertThat(parsed.embedUrl()).isEqualTo("https://www.youtube-nocookie.com/embed/dQw4w9WgXcQ");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "https://vimeo.com/123456789",
            "https://www.vimeo.com/123456789",
            "https://player.vimeo.com/video/123456789",
            "https://vimeo.com/channels/staffpicks/123456789"
    })
    void parsesValidVimeoUrlsToCanonicalPlayerEmbed(String url) {
        ExternalVideoUrlParser.ParsedExternalVideo parsed = parser.parse(url);
        assertThat(parsed.provider()).isEqualTo(ExternalVideoProvider.VIMEO);
        assertThat(parsed.videoId()).isEqualTo("123456789");
        assertThat(parsed.embedUrl()).isEqualTo("https://player.vimeo.com/video/123456789");
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "http://www.youtube.com/watch?v=dQw4w9WgXcQ",
            "https://dailymotion.com/video/x8abcde",
            "https://evil.example.com/watch?v=dQw4w9WgXcQ",
            "https://www.youtube.com/watch?v=short",
            "https://vimeo.com/notanumber",
            "javascript:alert(1)"
    })
    void rejectsUnsupportedOrMalformedVideoUrls(String url) {
        assertThatThrownBy(() -> parser.parse(url))
                .isInstanceOf(SkillCraftException.class);
    }

    @Test
    void rejectsBlankUrl() {
        assertThatThrownBy(() -> parser.parse("   "))
                .isInstanceOf(SkillCraftException.class)
                .hasMessageContaining("required");
    }
}
