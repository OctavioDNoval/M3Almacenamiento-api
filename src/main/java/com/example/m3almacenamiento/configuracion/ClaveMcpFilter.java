package com.example.m3almacenamiento.configuracion;

import com.example.m3almacenamiento.servicios.ClaveMcpService;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Optional;

/**
 * Autentica /mcp con la clave personal del administrador (no con el JWT del panel).
 * Fuera de /mcp la clave no sirve para nada.
 */
@Component
@RequiredArgsConstructor
public class ClaveMcpFilter extends OncePerRequestFilter {
    static final String RUTA = "/mcp";
    static final RequestMatcher ES_MCP = PathPatternRequestMatcher.withDefaults().matcher(RUTA);
    private static final String PREFIX = "Bearer ";

    private final ClaveMcpService claveMcpService;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !ES_MCP.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        Optional<String> email = header != null && header.startsWith(PREFIX)
                ? claveMcpService.autenticar(header.substring(PREFIX.length()).trim())
                : Optional.empty();

        if (email.isEmpty()) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            return;
        }

        // Mismo nombre (email) que con el JWT: la auditoría queda a nombre del dueño de la clave
        SecurityContext contexto = SecurityContextHolder.createEmptyContext();
        contexto.setAuthentication(new UsernamePasswordAuthenticationToken(
                email.get(), null, List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));
        SecurityContextHolder.setContext(contexto);
        filterChain.doFilter(request, response);
    }
}
