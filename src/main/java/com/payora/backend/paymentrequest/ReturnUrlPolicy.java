package com.payora.backend.paymentrequest;

import java.net.URI;
import java.net.URISyntaxException;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

public final class ReturnUrlPolicy {

    private final boolean allowInsecureLocalhost;

    public ReturnUrlPolicy(boolean allowInsecureLocalhost) {
        this.allowInsecureLocalhost = allowInsecureLocalhost;
    }

    /** Returns the trimmed URL, null when no URL was given, or throws INVALID_RETURN_URL. */
    public String validate(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String value = raw.trim();
        try {
            URI uri = new URI(value);
            String host = uri.getHost();
            boolean https = "https".equalsIgnoreCase(uri.getScheme());
            boolean localHttp = allowInsecureLocalhost
                    && "http".equalsIgnoreCase(uri.getScheme())
                    && ("localhost".equalsIgnoreCase(host) || "127.0.0.1".equals(host));

            // user:password@ in a URL is a classic phishing trick, so it is never accepted
            if (host == null || uri.getUserInfo() != null || !(https || localHttp)) {
                throw invalid();
            }
            return value;
        } catch (URISyntaxException e) {
            throw invalid();
        }
    }

    private static AppException invalid() {
        return new AppException(ErrorCode.INVALID_RETURN_URL);
    }
}