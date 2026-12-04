package com.apexgestor.security;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.time.Duration;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Service;

/**
 * Gerencia cookie HttpOnly/SameSite=Strict para refresh tokens em clientes Web,
 * preservando compatibilidade com clientes nativos (Electron/Mobile) que usam corpo JSON.
 */
@Service
public class AuthCookieService {

    public static final String REFRESH_COOKIE_NAME = "apex_refresh_token";
    public static final String CLIENT_HEADER = "X-Apex-Client";
    public static final String PLATFORM_HEADER = "X-Client-Platform";

    private final boolean cookieSecure;
    private final long refreshTokenDays;

    public AuthCookieService(
            @Value("${apex.security.cookie.secure:false}") boolean cookieSecure,
            @Value("${apex.security.jwt.refresh-token-days:30}") long refreshTokenDays) {
        this.cookieSecure = cookieSecure;
        this.refreshTokenDays = Math.max(1L, refreshTokenDays);
    }

    public boolean isCookieMode(HttpServletRequest request) {
        if (request == null) {
            return false;
        }
        String client = request.getHeader(CLIENT_HEADER);
        if ("web".equalsIgnoreCase(client)) {
            return true;
        }
        String platform = request.getHeader(PLATFORM_HEADER);
        if ("web".equalsIgnoreCase(platform)) {
            return true;
        }
        return extractRefreshToken(request) != null;
    }

    public String extractRefreshToken(HttpServletRequest request) {
        if (request == null || request.getCookies() == null) {
            return null;
        }
        for (Cookie cookie : request.getCookies()) {
            if (REFRESH_COOKIE_NAME.equals(cookie.getName()) && cookie.getValue() != null
                    && !cookie.getValue().isBlank()) {
                return cookie.getValue().trim();
            }
        }
        return null;
    }

    public void writeRefreshCookie(HttpServletResponse response, String refreshToken, HttpServletRequest request) {
        if (response == null || refreshToken == null || refreshToken.isBlank()) {
            return;
        }
        ResponseCookie cookie = ResponseCookie.from(REFRESH_COOKIE_NAME, refreshToken)
                .httpOnly(true)
                .secure(resolveSecure(request))
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(Duration.ofDays(refreshTokenDays))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    public void clearRefreshCookie(HttpServletResponse response, HttpServletRequest request) {
        if (response == null) {
            return;
        }
        ResponseCookie cleared = ResponseCookie.from(REFRESH_COOKIE_NAME, "")
                .httpOnly(true)
                .secure(resolveSecure(request))
                .sameSite("Strict")
                .path("/api/auth")
                .maxAge(0)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cleared.toString());
    }

    private boolean resolveSecure(HttpServletRequest request) {
        return cookieSecure || (request != null && request.isSecure());
    }
}
