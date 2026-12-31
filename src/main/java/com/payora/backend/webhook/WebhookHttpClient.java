package com.payora.backend.webhook;

import java.io.IOException;
import java.io.InterruptedIOException;
import java.net.InetAddress;
import java.net.SocketException;
import java.net.URI;
import java.net.UnknownHostException;
import java.util.Map;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.regex.Pattern;

import javax.net.ssl.SSLException;

import org.apache.hc.client5.http.classic.methods.HttpPost;
import org.apache.hc.client5.http.config.ConnectionConfig;
import org.apache.hc.client5.http.config.RequestConfig;
import org.apache.hc.client5.http.impl.classic.CloseableHttpClient;
import org.apache.hc.client5.http.impl.classic.HttpClients;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManager;
import org.apache.hc.client5.http.impl.io.PoolingHttpClientConnectionManagerBuilder;
import org.apache.hc.core5.http.ContentType;
import org.apache.hc.core5.http.io.entity.StringEntity;
import org.apache.hc.core5.util.Timeout;
import org.springframework.stereotype.Component;

import jakarta.annotation.PreDestroy;

@Component
public class WebhookHttpClient {

    private static final String BLOCKED_TEXT = "The webhook URL points to a blocked network address";
    private static final Pattern NUMERIC_HOST = Pattern.compile("^[0-9.]+$");

    /** statusCode is null when no response arrived. The error text never contains internal details. */
    public record DeliveryResult(Integer statusCode, String error) {
        public boolean delivered() {
            return statusCode != null && statusCode >= 200 && statusCode < 300;
        }
    }

    private final boolean allowLocalTargets;
    private final int totalTimeoutSeconds;
    private final CloseableHttpClient client;
    private final ScheduledExecutorService watchdog = Executors.newSingleThreadScheduledExecutor(task -> {
        Thread thread = new Thread(task, "webhook-watchdog");
        thread.setDaemon(true);
        return thread;
    });

    public WebhookHttpClient(WebhookProperties props) {
        this.allowLocalTargets = props.allowLocalTargets();
        this.totalTimeoutSeconds = props.totalTimeoutSeconds();

        PoolingHttpClientConnectionManager connections = PoolingHttpClientConnectionManagerBuilder.create()
                .setDnsResolver(new SafeDnsResolver(props.allowLocalTargets()))
                .setDefaultConnectionConfig(ConnectionConfig.custom()
                        .setConnectTimeout(Timeout.ofSeconds(props.connectTimeoutSeconds()))
                        .setSocketTimeout(Timeout.ofSeconds(props.responseTimeoutSeconds()))
                        .build())
                .build();

        this.client = HttpClients.custom()
                .setConnectionManager(connections)
                .setDefaultRequestConfig(RequestConfig.custom()
                        .setResponseTimeout(Timeout.ofSeconds(props.responseTimeoutSeconds()))
                        .setConnectionRequestTimeout(Timeout.ofSeconds(5))
                        .build())
                .setUserAgent("Payora-Webhooks/1.0")
                .disableRedirectHandling()          // a redirect could point at an internal address
                .disableAutomaticRetries()          // retries are ours: they are counted and spaced out
                .disableCookieManagement()
                .build();
    }

    /** Never throws. The response body is never read into memory, stored or returned. */
    public DeliveryResult post(String url, Map<String, String> headers, String body) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            return new DeliveryResult(null, "The webhook URL is invalid");
        }
        if (isBlockedLiteral(uri.getHost())) {
            return new DeliveryResult(null, BLOCKED_TEXT);
        }

        HttpPost request = new HttpPost(uri);
        headers.forEach(request::setHeader);
        request.setEntity(new StringEntity(body, ContentType.APPLICATION_JSON));      // UTF-8, the signed bytes

        // The socket timeout only limits each single read, so a server that sends one byte every
        // few seconds could hold a worker forever. The watchdog puts a hard limit on the whole call.
        ScheduledFuture<?> guard = watchdog.schedule(request::cancel, totalTimeoutSeconds, TimeUnit.SECONDS);
        try {
            int status = client.execute(request, response -> response.getCode());
            return new DeliveryResult(status, null);
        } catch (IOException | RuntimeException e) {
            return new DeliveryResult(null, describe(e));
        } finally {
            guard.cancel(false);
        }
    }

    /** A URL with an IP address in it: check it right here, whatever the HTTP client does with literals. */
    private boolean isBlockedLiteral(String host) {
        if (allowLocalTargets || host == null) {
            return false;
        }
        String candidate = (host.startsWith("[") && host.endsWith("]")) ? host.substring(1, host.length() - 1) : host;
        if (!candidate.contains(":") && !NUMERIC_HOST.matcher(candidate).matches()) {
            return false;                       // a name: SafeDnsResolver checks it when connecting
        }
        try {
            return SafeAddressPolicy.isBlocked(InetAddress.getByName(candidate));   // a literal: no DNS lookup happens
        } catch (UnknownHostException e) {
            return true;
        }
    }

    private String describe(Exception e) {
        Throwable root = e;
        while (root.getCause() != null && root.getCause() != root) {
            root = root.getCause();
        }
        if (root instanceof UnknownHostException) {
            return SafeDnsResolver.BLOCKED_MESSAGE.equals(root.getMessage())
                    ? BLOCKED_TEXT : "The webhook host could not be found";
        }
        if (root instanceof SSLException) {
            return "The TLS handshake with your server failed";
        }
        if (root instanceof InterruptedIOException) {         // read timeout, connect timeout and the watchdog
            return "Your server took too long to answer";
        }
        if (root instanceof SocketException) {
            return "Could not connect to your server";
        }
        return "The delivery failed";
    }

    @PreDestroy
    void close() throws IOException {
        watchdog.shutdownNow();
        client.close();
    }
}