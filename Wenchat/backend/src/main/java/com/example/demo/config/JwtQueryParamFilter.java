package com.example.demo.config;

import com.example.demo.service.UserDetailsServiceImpl;
import com.example.demo.util.JwtUtil;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

@Slf4j
@Component
public class JwtQueryParamFilter extends OncePerRequestFilter {

    private final JwtUtil jwtUtil;
    private final UserDetailsServiceImpl userDetailsService;

    public JwtQueryParamFilter(JwtUtil jwtUtil, UserDetailsServiceImpl userDetailsService) {
        this.jwtUtil = jwtUtil;
        this.userDetailsService = userDetailsService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {

        try {
            String requestURI = request.getRequestURI();

            // Only process WebSocket endpoints
            if (!requestURI.startsWith("/ws")) {
                chain.doFilter(request, response);
                return;
            }

            // Extract token from query parameter if present
            String token = request.getParameter("token");

            if (token != null && !token.isEmpty()) {
                log.debug("🔍 Found JWT token in query parameter for {}", requestURI);

                try {
                    // Extract username from token
                    String username = jwtUtil.extractUsername(token);

                    if (username != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                        log.info("✅ Authenticating WebSocket request with JWT from query param for user: {}", username);

                        UserDetails userDetails = userDetailsService.loadUserByUsername(username);

                        if (jwtUtil.validateToken(token, userDetails)) {
                            UsernamePasswordAuthenticationToken authentication = new UsernamePasswordAuthenticationToken(
                                    userDetails, null, userDetails.getAuthorities());
                            authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                            SecurityContextHolder.getContext().setAuthentication(authentication);
                            log.info("✅ Successfully authenticated via query parameter token");
                        } else {
                            log.warn("⚠️ Invalid JWT token in query parameter");
                        }
                    }
                } catch (Exception e) {
                    log.warn("⚠️ Error processing JWT from query parameter: {}", e.getMessage());
                    // Continue anyway - allow the request to proceed
                }
            } else {
                log.debug("⚠️ No JWT token found in query parameter for WebSocket request");
            }

        } catch (Exception e) {
            log.error("❌ Error in JwtQueryParamFilter: {}", e.getMessage());
        }

        chain.doFilter(request, response);
    }
}
