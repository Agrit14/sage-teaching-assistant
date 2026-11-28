package com.sage.teachingassistant.research.service;

import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class UrlSecurityValidatorTest {

    private final UrlSecurityValidator validator = new UrlSecurityValidator();

    @Test
    void normalizesValidHttpsUrlAndStripsTrackingParams() {
        var res = validator.validateAndNormalize(
                "HTTPS://Example.COM/docs/page/?utm_source=twitter&id=42&fbclid=abc#section", false);

        assertThat(res.valid()).isTrue();
        assertThat(res.domain()).isEqualTo("example.com");
        assertThat(res.normalizedUrl()).isEqualTo("https://example.com/docs/page?id=42");
    }

    @Test
    void rejectsNonHttpProtocols() {
        assertThat(validator.validateAndNormalize("file:///etc/passwd", false).valid()).isFalse();
        assertThat(validator.validateAndNormalize("ftp://example.com/file", false).valid()).isFalse();
        assertThat(validator.validateAndNormalize("javascript:alert(1)", false).valid()).isFalse();
    }

    @Test
    void blocksLocalhostAndInternalHosts() {
        assertThat(validator.validateAndNormalize("http://localhost:8080/admin", false).valid()).isFalse();
        assertThat(validator.validateAndNormalize("http://127.0.0.1/secret", false).valid()).isFalse();
        assertThat(validator.validateAndNormalize("http://metadata.google.internal/computeMetadata/v1/", false).valid()).isFalse();
        assertThat(validator.validateAndNormalize("http://service.internal/api", false).valid()).isFalse();
    }

    @Test
    void blocksPrivateAndLinkLocalIpAddressesWithDnsCheck() {
        assertThat(validator.validateAndNormalize("http://169.254.169.254/latest/meta-data/", true).valid()).isFalse();
        assertThat(validator.validateAndNormalize("http://10.0.0.1/internal", true).valid()).isFalse();
        assertThat(validator.validateAndNormalize("http://192.168.1.10/router", true).valid()).isFalse();
    }
}
