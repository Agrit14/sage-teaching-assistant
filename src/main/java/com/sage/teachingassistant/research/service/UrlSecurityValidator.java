package com.sage.teachingassistant.research.service;

import org.springframework.stereotype.Component;

import java.net.InetAddress;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.UnknownHostException;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Validates and normalizes URLs with SSRF protection (protocol checks, private/loopback/link-local blocking,
 * and DNS resolution verification).
 */
@Component
public class UrlSecurityValidator {

    private static final Set<String> TRACKING_PARAMS = Set.of(
            "utm_source", "utm_medium", "utm_campaign", "utm_term", "utm_content",
            "fbclid", "gclid", "mc_cid", "mc_eid", "igshid", "yclid"
    );

    private static final Set<String> BLOCKED_HOSTNAMES = Set.of(
            "localhost", "127.0.0.1", "0.0.0.0", "::1", "[::1]", "metadata.google.internal"
    );

    public record ValidationResult(boolean valid, String normalizedUrl, String domain, String reason) {
        public static ValidationResult ok(String normalizedUrl, String domain) {
            return new ValidationResult(true, normalizedUrl, domain, null);
        }

        public static ValidationResult rejected(String reason) {
            return new ValidationResult(false, null, null, reason);
        }
    }

    public ValidationResult validateAndNormalize(String rawUrl) {
        return validateAndNormalize(rawUrl, true);
    }

    public ValidationResult validateAndNormalize(String rawUrl, boolean resolveDns) {
        if (rawUrl == null || rawUrl.isBlank()) {
            return ValidationResult.rejected("URL is blank");
        }

        URI uri;
        try {
            uri = new URI(rawUrl.trim());
        } catch (URISyntaxException e) {
            return ValidationResult.rejected("Invalid URL syntax: " + e.getMessage());
        }

        String scheme = uri.getScheme() != null ? uri.getScheme().toLowerCase(Locale.ROOT) : "";
        if (!"http".equals(scheme) && !"https".equals(scheme)) {
            return ValidationResult.rejected("Unsupported protocol: " + scheme);
        }

        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return ValidationResult.rejected("Missing host");
        }
        String lowerHost = host.toLowerCase(Locale.ROOT);

        if (BLOCKED_HOSTNAMES.contains(lowerHost)
                || lowerHost.endsWith(".local")
                || lowerHost.endsWith(".internal")
                || lowerHost.endsWith(".localhost")) {
            return ValidationResult.rejected("Blocked internal/local host: " + lowerHost);
        }

        if (resolveDns) {
            try {
                InetAddress[] addresses = InetAddress.getAllByName(lowerHost);
                if (addresses.length == 0) {
                    return ValidationResult.rejected("DNS resolution returned no addresses");
                }
                for (InetAddress addr : addresses) {
                    if (isRestrictedAddress(addr)) {
                        return ValidationResult.rejected("Host resolves to restricted/private IP: " + addr.getHostAddress());
                    }
                }
            } catch (UnknownHostException e) {
                return ValidationResult.rejected("DNS resolution failed for host: " + lowerHost);
            }
        }

        String normalized = normalizeUri(uri, scheme, lowerHost);
        return ValidationResult.ok(normalized, lowerHost);
    }

    private boolean isRestrictedAddress(InetAddress addr) {
        if (addr.isAnyLocalAddress()
                || addr.isLoopbackAddress()
                || addr.isLinkLocalAddress()
                || addr.isSiteLocalAddress()
                || addr.isMulticastAddress()) {
            return true;
        }
        byte[] bytes = addr.getAddress();
        if (bytes.length == 4) {
            int b0 = bytes[0] & 0xFF;
            int b1 = bytes[1] & 0xFF;
            // 100.64.0.0/10 (Carrier-grade NAT) or 169.254.0.0/16 (link-local/cloud metadata)
            if (b0 == 100 && b1 >= 64 && b1 <= 127) {
                return true;
            }
            if (b0 == 169 && b1 == 254) {
                return true;
            }
            if (b0 == 0) {
                return true;
            }
        }
        return false;
    }

    private String normalizeUri(URI uri, String scheme, String lowerHost) {
        int port = uri.getPort();
        boolean defaultPort = (port == -1)
                || ("http".equals(scheme) && port == 80)
                || ("https".equals(scheme) && port == 443);

        String path = uri.getRawPath();
        if (path == null || path.isEmpty()) {
            path = "/";
        } else if (path.length() > 1 && path.endsWith("/")) {
            path = path.substring(0, path.length() - 1);
        }

        String query = uri.getRawQuery();
        String filteredQuery = null;
        if (query != null && !query.isBlank()) {
            List<String> kept = Arrays.stream(query.split("&"))
                    .filter(part -> !part.isBlank())
                    .filter(part -> {
                        int eq = part.indexOf('=');
                        String key = (eq >= 0 ? part.substring(0, eq) : part).toLowerCase(Locale.ROOT);
                        return !TRACKING_PARAMS.contains(key);
                    })
                    .sorted()
                    .collect(Collectors.toList());
            if (!kept.isEmpty()) {
                filteredQuery = String.join("&", kept);
            }
        }

        StringBuilder sb = new StringBuilder();
        sb.append(scheme).append("://").append(lowerHost);
        if (!defaultPort) {
            sb.append(":").append(port);
        }
        sb.append(path);
        if (filteredQuery != null) {
            sb.append("?").append(filteredQuery);
        }
        return sb.toString();
    }
}
