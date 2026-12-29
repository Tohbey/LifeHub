package com.lifehub.notification.push;

import java.net.URI;
import java.util.List;
import java.util.Locale;

/**
 * Decides whether a subscription endpoint is safe to send to. The server makes HTTP requests to these URLs, so only
 * HTTPS URLs on known push services are accepted; anything else (an internal address, another port) is refused.
 */
public final class PushEndpointPolicy {

    static final int MAX_LENGTH = 500;

    private final List<String> allowedHosts;

    /** @param allowedHosts push service hosts; a subdomain of one is allowed too */
    public PushEndpointPolicy(List<String> allowedHosts) {
        this.allowedHosts = allowedHosts.stream().map(h -> h.strip().toLowerCase(Locale.ROOT)).filter(h -> !h.isEmpty())
                .toList();
    }

    /** True when the endpoint is an HTTPS URL on an allowed push service, on the default port, with no user info. */
    public boolean allows(String endpoint) {
        if (endpoint == null || endpoint.length() > MAX_LENGTH) {
            return false;
        }
        URI uri;
        try {
            uri = new URI(endpoint);
        } catch (Exception ex) {
            return false;
        }
        if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null || uri.getRawUserInfo() != null
                || (uri.getPort() != -1 && uri.getPort() != 443)) {
            return false;
        }
        String host = uri.getHost().toLowerCase(Locale.ROOT);
        return allowedHosts.stream().anyMatch(allowed -> host.equals(allowed) || host.endsWith("." + allowed));
    }
}
