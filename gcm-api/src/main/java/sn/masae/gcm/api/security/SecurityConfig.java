package sn.masae.gcm.api.security;

import com.nimbusds.jose.jwk.source.ImmutableSecret;
import org.springframework.context.annotation.Bean;
import org.springframework.security.authentication.AbstractAuthenticationToken;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.CredentialsExpiredException;
import org.springframework.security.authentication.DisabledException;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import sn.masae.gcm.domain.entity.Utilisateur;
import sn.masae.gcm.domain.repository.UtilisateurRepository;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationConverter;
import org.springframework.security.oauth2.server.resource.authentication.JwtGrantedAuthoritiesConverter;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import sn.masae.gcm.api.config.GcmProperties;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * Sécurité : API sans état, jetons JWT HS256 portant les rôles (ROLE_*) et la structure de rattachement.
 */
@Configuration
@EnableMethodSecurity
public class SecurityConfig {

    static final String MOT_DE_PASSE_A_CHANGER = "MOT_DE_PASSE_A_CHANGER";

    private final SecretKey key;

    public SecurityConfig(GcmProperties props) {
        String secret = props.jwtSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("gcm.jwt-secret doit contenir au moins 32 octets (variable GCM_JWT_SECRET)");
        }
        this.key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
    }

    @Bean
    public SecurityFilterChain filterChain(HttpSecurity http, ApiKeyFilter apiKeyFilter, RestAuthEntryPoint entryPoint,
                                           UtilisateurRepository utilisateurs) throws Exception {
        JwtAuthenticationConverter roles = jwtAuthenticationConverter();
        http.csrf(c -> c.disable())
                .cors(c -> { })
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(a -> a
                        .requestMatchers(HttpMethod.POST, "/api/auth/login").permitAll()
                        .requestMatchers("/actuator/health", "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html").permitAll()
                        .requestMatchers("/api/interop/**").hasRole("INTEROP")
                        .requestMatchers("/api/auth/moi", "/api/auth/mot-de-passe", "/api/auth/renouveler", "/api/auth/deconnexion").authenticated()
                        .requestMatchers("/api/**").access((auth, ctx) -> new AuthorizationDecision(sansMotDePasseAChanger(auth.get())))
                        .anyRequest().permitAll())
                .exceptionHandling(e -> e.authenticationEntryPoint(entryPoint))
                .oauth2ResourceServer(o -> o.jwt(j -> j.jwtAuthenticationConverter(jwt -> {
                            Utilisateur u = utilisateurs.findByLogin(jwt.getSubject()).filter(Utilisateur::isActif)
                                    .orElseThrow(() -> new DisabledException("Compte désactivé ou inexistant"));
                            // Jeton émis avant une déconnexion ou un changement de mot de passe : refusé.
                            Object ver = jwt.getClaim("ver");
                            if (!(ver instanceof Number n) || n.intValue() != u.getVersionJeton()) {
                                throw new CredentialsExpiredException("Session fermée : reconnectez-vous");
                            }
                            AbstractAuthenticationToken a = roles.convert(jwt);
                            if (!u.isMotDePasseAChanger()) return a;
                            List<GrantedAuthority> droits = new ArrayList<>(a.getAuthorities());
                            droits.add(new SimpleGrantedAuthority(MOT_DE_PASSE_A_CHANGER));
                            return new JwtAuthenticationToken(jwt, droits, a.getName());
                        }))
                        .authenticationEntryPoint(entryPoint))
                .addFilterBefore(apiKeyFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    /** Tant que le mot de passe initial n'est pas changé, seules les routes de compte ({@code /api/auth/...}) sont ouvertes. */
    private static boolean sansMotDePasseAChanger(Authentication a) {
        return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken)
                && a.getAuthorities().stream().noneMatch(d -> MOT_DE_PASSE_A_CHANGER.equals(d.getAuthority()));
    }

    @Bean
    public JwtEncoder jwtEncoder() {
        return new NimbusJwtEncoder(new ImmutableSecret<>(key));
    }

    @Bean
    public JwtDecoder jwtDecoder() {
        return NimbusJwtDecoder.withSecretKey(key).macAlgorithm(MacAlgorithm.HS256).build();
    }

    @Bean
    public JwtAuthenticationConverter jwtAuthenticationConverter() {
        JwtGrantedAuthoritiesConverter g = new JwtGrantedAuthoritiesConverter();
        g.setAuthoritiesClaimName("roles");
        g.setAuthorityPrefix("ROLE_");
        JwtAuthenticationConverter c = new JwtAuthenticationConverter();
        c.setJwtGrantedAuthoritiesConverter(g);
        return c;
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
