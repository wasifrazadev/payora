package com.payora.backend.webhook;

import java.net.InetAddress;
import java.net.UnknownHostException;

import org.apache.hc.client5.http.SystemDefaultDnsResolver;

/**
 * The address that is checked is the address that is used: the HTTP client connects to whatever this
 * resolver returns, so a hostname cannot pass the check and then connect somewhere else (DNS rebinding).
 * If ANY address of a name is blocked, the whole name is refused.
 */
public class SafeDnsResolver extends SystemDefaultDnsResolver {

    public static final String BLOCKED_MESSAGE = "blocked network address";

    private final boolean allowLocalTargets;

    public SafeDnsResolver(boolean allowLocalTargets) {
        this.allowLocalTargets = allowLocalTargets;
    }

    @Override
    public InetAddress[] resolve(String host) throws UnknownHostException {
        InetAddress[] addresses = super.resolve(host);
        if (!allowLocalTargets) {
            for (InetAddress address : addresses) {
                if (SafeAddressPolicy.isBlocked(address)) {
                    throw new UnknownHostException(BLOCKED_MESSAGE);
                }
            }
        }
        return addresses;
    }
}