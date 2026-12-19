package pl.printo3d.onedcutter.cutter1d.utility;

import java.io.IOException;

import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import pl.printo3d.onedcutter.cutter1d.services.JwtUserDetailsService;

/**
 * Uwierzytelnia żądanie na podstawie nagłówka "Authorization: Bearer ...". Zły/wygasły token albo
 * nieistniejący już użytkownik = żądanie anonimowe (chronione ścieżki odpowiedzą wtedy 401), zamiast
 * wyjątku z filtra, który wcześniej kończył się 500.
 */
@Component
public class JWTFilter extends OncePerRequestFilter {

    private final JwtUserDetailsService userDetailsService;
    private final JWTUtil jwtUtil;

    public JWTFilter(JwtUserDetailsService userDetailsService, JWTUtil jwtUtil) {
        this.userDetailsService = userDetailsService;
        this.jwtUtil = jwtUtil;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {

        String authHeader = request.getHeader("Authorization");
        if (authHeader != null && authHeader.startsWith("Bearer ")
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            try {
                String username = jwtUtil.validateAndGetUsername(authHeader.substring(7));
                UserDetails userDetails = userDetailsService.findByUsername(username);
                if (userDetails != null) {
                    var auth = new UsernamePasswordAuthenticationToken(userDetails, null, userDetails.getAuthorities());
                    auth.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (JwtException | IllegalArgumentException e) {
                // anonimowo — decyzję (401 albo dostęp publiczny) podejmuje SecurityFilterChain
            }
        }

        filterChain.doFilter(request, response);
    }
}
