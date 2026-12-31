package com.payora.backend.webhook;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

public final class WebhookUrlPolicy {

    // Labels separated by dots, ending in a letters-only top level domain. This rules out IP addresses
    // (127.0.0.1, [::1], 2130706433) and single-word hosts (localhost, intranet) in one go.
    private static final Pattern DOMAIN =
            Pattern.compile("^([a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z][a-z0-9-]{0,61}$");
    private static final List<String> INTERNAL_SUFFIXES = List.of(".local", ".localhost", ".internal", ".localdomain");
    private static final Set<Integer> ALLOWED_PORTS = Set.of(-1, 443, 8443);

    private final boolean allowLocalTargets;

    public WebhookUrlPolicy(boolean allowLocalTargets) {
        this.allowLocalTargets = allowLocalTargets;
    }

    /** Returns the trimmed URL, or throws INVALID_WEBHOOK_URL. */
    public String validate(String raw) {
        if (raw == null || raw.isBlank()) {
            throw invalid("Webhook URL is required");
        }
        String value = raw.trim();
        if (value.length() > 500) {
            throw invalid("Webhook URL is too long");
        }

        URI uri;
        try {
            uri = new URI(value);
        } catch (URISyntaxException e) {
            throw invalid("Webhook URL is not valid");
        }

        // user:password@ in a URL is a classic trick, and a fragment is never sent to the server
        if (uri.getHost() == null || uri.getUserInfo() != null || uri.getFragment() != null) {
            throw invalid("Webhook URL is not valid");
        }
        boolean https = "https".equalsIgnoreCase(uri.getScheme());
        boolean http = "http".equalsIgnoreCase(uri.getScheme());

        if (allowLocalTargets) {                       // development: any http(s) URL, localhost included
            if (!https && !http) {
                throw invalid("Webhook URL must start with http:// or https://");
            }
            return value;
        }

        if (!https) {
            throw invalid("Webhook URL must use https");
        }
        if (!ALLOWED_PORTS.contains(uri.getPort())) {
            throw invalid("Webhook URL can only use port 443 or 8443");
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        if (!DOMAIN.matcher(host).matches() || INTERNAL_SUFFIXES.stream().anyMatch(host::endsWith)) {
            throw invalid("Webhook URL must use a public domain name, not an IP address or an internal name");
        }
        return value;
    }

    private static AppException invalid(String message) {
        return new AppException(ErrorCode.INVALID_WEBHOOK_URL, message);
    }
}