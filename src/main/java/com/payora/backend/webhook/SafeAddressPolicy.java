package com.payora.backend.webhook;

import java.net.InetAddress;
import java.util.Arrays;

public final class SafeAddressPolicy {

    private SafeAddressPolicy() {}

    /** True for every address that must never be called on behalf of a merchant. */
    public static boolean isBlocked(InetAddress address) {
        byte[] b = address.getAddress();
        if (b.length == 4) {
            return isBlockedIpv4(b);
        }
        byte[] embedded = embeddedIpv4(b);
        return embedded != null ? isBlockedIpv4(embedded) : isBlockedIpv6(b);
    }

    private static boolean isBlockedIpv4(byte[] b) {
        int o1 = b[0] & 0xff;
        int o2 = b[1] & 0xff;
        int o3 = b[2] & 0xff;
        return o1 == 0                                       // 0.0.0.0/8, "this network"
                || o1 == 10                                  // private
                || o1 == 127                                 // loopback
                || (o1 == 100 && o2 >= 64 && o2 <= 127)      // 100.64.0.0/10, carrier-grade NAT
                || (o1 == 169 && o2 == 254)                  // link-local, includes the cloud metadata address
                || (o1 == 172 && o2 >= 16 && o2 <= 31)       // private
                || (o1 == 192 && o2 == 168)                  // private
                || (o1 == 192 && o2 == 0 && (o3 == 0 || o3 == 2))     // 192.0.0.0/24 and documentation
                || (o1 == 198 && (o2 == 18 || o2 == 19))              // benchmarking
                || (o1 == 198 && o2 == 51 && o3 == 100)               // documentation
                || (o1 == 203 && o2 == 0 && o3 == 113)                // documentation
                || o1 >= 224;                                         // multicast, reserved and broadcast
    }

    private static boolean isBlockedIpv6(byte[] b) {
        // "::" and "::1" never get here: embeddedIpv4() turns them into 0.0.0.0 and 0.0.0.1
        return inPrefix(b, new int[] {0xfe, 0x80}, 10)                 // fe80::/10 link-local
                || inPrefix(b, new int[] {0xfc}, 7)                    // fc00::/7 unique local
                || inPrefix(b, new int[] {0xff}, 8)                    // ff00::/8 multicast
                || inPrefix(b, new int[] {0x20, 0x01, 0x0d, 0xb8}, 32) // 2001:db8::/32 documentation
                || inPrefix(b, new int[] {0x20, 0x01, 0x00, 0x00}, 32) // 2001::/32 Teredo
                || inPrefix(b, new int[] {0x20, 0x02}, 16);            // 2002::/16 6to4
    }

    /** The IPv4 address hidden inside an IPv6 one (::ffff:a.b.c.d, ::a.b.c.d, 64:ff9b::a.b.c.d), or null. */
    private static byte[] embeddedIpv4(byte[] b) {
        boolean firstTenZero = true;
        for (int i = 0; i < 10; i++) {
            if (b[i] != 0) {
                firstTenZero = false;
                break;
            }
        }
        boolean mapped = firstTenZero && b[10] == (byte) 0xff && b[11] == (byte) 0xff;
        boolean compatible = firstTenZero && b[10] == 0 && b[11] == 0;
        boolean nat64 = inPrefix(b, new int[] {0x00, 0x64, 0xff, 0x9b, 0, 0, 0, 0, 0, 0, 0, 0}, 96);
        return (mapped || compatible || nat64) ? Arrays.copyOfRange(b, 12, 16) : null;
    }

    private static boolean inPrefix(byte[] address, int[] prefix, int bits) {
        int fullBytes = bits / 8;
        for (int i = 0; i < fullBytes; i++) {
            if ((address[i] & 0xff) != prefix[i]) {
                return false;
            }
        }
        int rest = bits % 8;
        if (rest == 0) {
            return true;
        }
        int mask = (0xff << (8 - rest)) & 0xff;
        return (address[fullBytes] & mask) == (prefix[fullBytes] & mask);
    }
}