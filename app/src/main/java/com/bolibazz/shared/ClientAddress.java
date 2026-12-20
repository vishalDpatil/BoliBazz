package com.bolibazz.shared;

import jakarta.servlet.http.HttpServletRequest;

/**
 * The client's address for rate limiting. Uses the servlet remote address only; behind Caddy this becomes the
 * real client address once `server.forward-headers-strategy=native` is set for the trusted proxy (module 7).
 */
public final class ClientAddress {

    private ClientAddress() {
    }

    public static String of(HttpServletRequest request) {
        return request.getRemoteAddr();
    }
}
