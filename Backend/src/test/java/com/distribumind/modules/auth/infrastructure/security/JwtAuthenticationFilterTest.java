package com.distribumind.modules.auth.infrastructure.security;

import com.distribumind.modules.auth.application.service.AppUserDetailsService;
import com.distribumind.modules.auth.application.service.JwtService;
import io.jsonwebtoken.Claims;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.Mockito.*;

class JwtAuthenticationFilterTest {
    private final JwtService jwtService = mock(JwtService.class);
    private final AppUserDetailsService userDetailsService = mock(AppUserDetailsService.class);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void disabledUserIsNotAuthenticatedFromAnAccessToken() throws Exception {
        Claims claims = mock(Claims.class);
        UserDetails disabledUser = mock(UserDetails.class);
        FilterChain chain = mock(FilterChain.class);
        when(jwtService.parse("access-token")).thenReturn(claims);
        when(claims.get("type", String.class)).thenReturn("access");
        when(claims.getSubject()).thenReturn("disabled@example.test");
        UUID userId = UUID.randomUUID();
        when(claims.get("uid", String.class)).thenReturn(userId.toString());
        when(claims.get("sid", String.class)).thenReturn("session");
        when(userDetailsService.loadActiveSession("disabled@example.test", userId, "session"))
                .thenReturn(disabledUser);
        when(disabledUser.isEnabled()).thenReturn(false);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer access-token");
        MockHttpServletResponse response = new MockHttpServletResponse();

        new JwtAuthenticationFilter(jwtService, userDetailsService)
                .doFilter(request, response, chain);

        assertNull(SecurityContextHolder.getContext().getAuthentication());
        verify(chain).doFilter(request, response);
    }
}
