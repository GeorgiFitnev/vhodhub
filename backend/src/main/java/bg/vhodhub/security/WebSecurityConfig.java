package bg.vhodhub.security;

import org.springframework.context.annotation.*;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.method.support.HandlerMethodArgumentResolver;
import org.springframework.web.servlet.config.annotation.*;

import java.util.List;

@Configuration
@EnableWebSecurity
public class WebSecurityConfig implements WebMvcConfigurer {

    private final RoleAuthorizationInterceptor interceptor;
    private final ActiveContextArgumentResolver resolver;

    public WebSecurityConfig(RoleAuthorizationInterceptor i, ActiveContextArgumentResolver r) { this.interceptor = i; this.resolver = r; }

    @Bean
    SecurityFilterChain api(HttpSecurity http, ContextResolutionFilter ctxFilter) throws Exception {
        http.csrf(AbstractHttpConfigurer::disable)                       // stateless bearer API
            .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
            .authorizeHttpRequests(a -> a
                .requestMatchers("/api/v1/auth/**", "/actuator/health").permitAll()
                .anyRequest().authenticated())
            .oauth2ResourceServer(o -> o.jwt(Customizer.withDefaults())) // JwtDecoder bean: HS256/RS256 self-issued access tokens (sub = userId)
            .addFilterAfter(ctxFilter, BearerTokenAuthenticationFilter.class);
        return http.build();
    }

    @Override public void addInterceptors(InterceptorRegistry r) { r.addInterceptor(interceptor); }
    @Override public void addArgumentResolvers(List<HandlerMethodArgumentResolver> r) { r.add(resolver); }
}
