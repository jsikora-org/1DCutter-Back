package pl.printo3d.onedcutter.cutter1d;

import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import pl.printo3d.onedcutter.cutter1d.utility.JWTFilter;

/**
 * Bezstanowe API z JWT. Publiczne są tylko: rejestracja, logowanie, liczenie dla niezalogowanych
 * (/cutfree), health i dokumentacja OpenAPI. Reszta wymaga ważnego tokena — brak/zły/wygasły token
 * daje 401 (wcześniej żadna ścieżka nie była chroniona, a endpointy zalogowanego użytkownika
 * wywalały się 500 przy braku principala).
 */
@Configuration
@EnableWebSecurity
public class SecurityConfig {

    private final JWTFilter jwtFilter;
    private final List<String> allowedOrigins;

    public SecurityConfig(JWTFilter jwtFilter,
            @Value("${app.cors.allowed-origins:http://localhost:4200}") List<String> allowedOrigins) {
        this.jwtFilter = jwtFilter;
        this.allowedOrigins = allowedOrigins;
    }

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
            .csrf(AbstractHttpConfigurer::disable)
            .cors(cors -> cors.configurationSource(corsConfigurationSource()))
            .sessionManagement(sm -> sm.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(auth -> auth
                .requestMatchers(HttpMethod.OPTIONS, "/**").permitAll()
                .requestMatchers(HttpMethod.POST, "/user/register", "/user/auth", "/cutfree", "/cut2dfree").permitAll()
                // tylko z wnętrza klastra: InternalQuoteController odrzuca zapytania, które przeszły przez proxy
                .requestMatchers(HttpMethod.POST, "/internal/quote2d").permitAll()
                .requestMatchers(HttpMethod.GET, "/share/**").permitAll()
                .requestMatchers("/actuator/health/**", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                .requestMatchers("/error").permitAll()
                .anyRequest().authenticated())
            .exceptionHandling(eh -> eh.authenticationEntryPoint(new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
            .addFilterBefore(jwtFilter, UsernamePasswordAuthenticationFilter.class);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // koszt 12; starsze hashe (10) działają dalej i są podbijane przy logowaniu (UserService.doLogin)
        return new BCryptPasswordEncoder(12);
    }

    /**
     * Na produkcji frontend woła API przez nginx z tego samego originu, więc CORS nie jest tam potrzebny;
     * lista originów służy lokalnemu dev (ng serve na :4200) i jest konfigurowalna przez
     * APP_CORS_ALLOWED_ORIGINS.
     */
    private CorsConfigurationSource corsConfigurationSource() {
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowedOrigins(allowedOrigins);
        config.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
        config.setAllowedHeaders(List.of("Authorization", "Cache-Control", "Content-Type"));
        config.setExposedHeaders(List.of("Authorization"));
        config.setAllowCredentials(true);
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        source.registerCorsConfiguration("/**", config);
        return source;
    }
}
