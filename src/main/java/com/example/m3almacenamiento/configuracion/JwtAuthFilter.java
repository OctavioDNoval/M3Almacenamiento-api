package com.example.m3almacenamiento.configuracion;

import com.example.m3almacenamiento.servicios.CustomUserDetailsService;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Component
@RequiredArgsConstructor
public class JwtAuthFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final CustomUserDetailsService customUserDetailsService;

    private static final String PREFIX = "Bearer ";

    // /mcp uses its own personal key (ClaveMcpFilter)
    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return ClaveMcpFilter.ES_MCP.matches(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        String authHeader=request.getHeader("Authorization");


        if( authHeader == null || !authHeader.startsWith(PREFIX)){
            filterChain.doFilter(request,response);
            return;
        }

        final String token =authHeader.substring(PREFIX.length());

        String email;
        try{
            email = jwtService.extractEmail(token);
        }catch (JwtException e){
            filterChain.doFilter(request,response);
            return;
        }

        if(email!= null && SecurityContextHolder.getContext().getAuthentication()==null){
            UserDetails userDetails = customUserDetailsService.loadUserByUsername(email);
            if(jwtService.isTokenValid(token,userDetails)){
                String role = jwtService.extractRole(token);
                if(!role.startsWith("ROLE_")){
                    role = "ROLE_" + role;
                }
                SimpleGrantedAuthority authority = new SimpleGrantedAuthority(role);
                UsernamePasswordAuthenticationToken authToken =
                        new UsernamePasswordAuthenticationToken(
                                userDetails,
                                null,
                                List.of(authority)
                        );
                authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authToken);
            }
        }
        filterChain.doFilter(request,response);
    }
}
