package com.bluefoxhost.core;

import com.bluefoxhost.core.api.NetworkAccessPolicy;

import java.net.IDN;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.util.Locale;

final class TargetPolicy {
    private TargetPolicy() {
    }

    static String validatedHost(String input, NetworkAccessPolicy policy) {
        if (input == null || input.isBlank()) {
            throw new IllegalArgumentException("target is required");
        }
        String host = input.trim();
        try {
            URI uri = URI.create(host.contains("://") ? host : "tcp://" + host);
            if (uri.getHost() != null) {
                host = uri.getHost();
            }
            host = IDN.toASCII(host.toLowerCase(Locale.ROOT));
            InetAddress[] addresses = InetAddress.getAllByName(host);
            if (addresses.length == 0) {
                throw new IllegalArgumentException("target could not be resolved");
            }
            if (policy == NetworkAccessPolicy.PUBLIC_ONLY) {
                for (InetAddress address : addresses) {
                    if (!isPublic(address)) {
                        throw new IllegalArgumentException("target resolves to a private or reserved address");
                    }
                }
            }
            return host;
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("target could not be resolved");
        }
    }

    static URI validatedHttpUri(String input, NetworkAccessPolicy policy) {
        try {
            URI uri = URI.create(input == null ? "" : input.trim());
            if (uri.getScheme() == null) {
                uri = URI.create("https://" + input.trim());
            }
            String scheme = uri.getScheme().toLowerCase(Locale.ROOT);
            if (!"http".equals(scheme) && !"https".equals(scheme)) {
                throw new IllegalArgumentException("URL scheme must be http or https");
            }
            if (uri.getUserInfo() != null || uri.getHost() == null) {
                throw new IllegalArgumentException("URL must contain a valid host and no credentials");
            }
            String host = validatedHost(uri.getHost(), policy);
            return new URI(scheme, null, host, uri.getPort(), uri.getPath(), uri.getQuery(), null);
        } catch (IllegalArgumentException exception) {
            throw exception;
        } catch (Exception exception) {
            throw new IllegalArgumentException("URL is invalid");
        }
    }

    private static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress()
                || address.isLoopbackAddress()
                || address.isLinkLocalAddress()
                || address.isSiteLocalAddress()
                || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = bytes[0] & 255;
            int second = bytes[1] & 255;
            if (first == 0 || first == 10 || first == 127 || first >= 224) return false;
            if (first == 100 && second >= 64 && second <= 127) return false;
            if (first == 169 && second == 254) return false;
            if (first == 172 && second >= 16 && second <= 31) return false;
            if (first == 192 && (second == 0 || second == 168)) return false;
            if (first == 198 && (second == 18 || second == 19)) return false;
        }
        if (address instanceof Inet6Address) {
            int first = bytes[0] & 255;
            if ((first & 0xfe) == 0xfc) return false;
            if (first == 0x20 && (bytes[1] & 255) == 0x01 && (bytes[2] & 255) == 0x0d && (bytes[3] & 255) == 0xb8) {
                return false;
            }
        }
        return true;
    }
}
