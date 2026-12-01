package edu.usm.ppdk.trigger.http;

import edu.usm.ppdk.cases.identity.IIdentityCase;
import edu.usm.ppdk.types.exception.BusinessException;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import org.springframework.security.web.context.SecurityContextHolderFilter;

@Configuration(proxyBeanMethods = false)
public class SecurityConfiguration {
    @Bean public UserDetailsService unusedFrameworkUsers() {
        return username -> { throw new UsernameNotFoundException("Framework login is disabled"); };
    }

    @Bean public SecurityFilterChain applicationSecurity(HttpSecurity http, ObjectProvider<IIdentityCase> identity,
                                                         ApiProblems problems, @Value("${ppdk.http.origin:https://localhost:8443}") String origin) throws Exception {
        http.sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .requestCache(c -> c.disable()).formLogin(c -> c.disable()).httpBasic(c -> c.disable()).logout(c -> c.disable())
                .authorizeHttpRequests(a -> a.requestMatchers("/actuator/health", "/actuator/health/**", "/content/**", "/error").permitAll()
                        .requestMatchers("/api/v1/auth/csrf", "/api/v1/auth/session", "/api/v1/auth/login").permitAll()
                        .requestMatchers("/api/v1/**").authenticated().anyRequest().denyAll())
                .exceptionHandling(e -> e.authenticationEntryPoint((request, response, denied) -> problems.write(request, response,
                                new BusinessException("AUTH_REQUIRED", "Current authentication is required")))
                        .accessDeniedHandler((request, response, denied) -> problems.write(request, response,
                                denied instanceof CsrfException ? new BusinessException("CSRF_INVALID", "Current CSRF token is required")
                                        : new BusinessException("ROLE_FORBIDDEN", "Current role is not allowed"))))
                .csrf(c -> c.csrfTokenRepository(new DatabaseCsrfTokenRepository())
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler())
                        .requireCsrfProtectionMatcher(r -> r.getRequestURI().startsWith("/api/v1/")
                                && !java.util.Set.of("GET", "HEAD", "OPTIONS", "TRACE").contains(r.getMethod())))
                .addFilterAfter(new SessionAuthenticationFilter(identity, problems, origin), SecurityContextHolderFilter.class)
                .addFilterAfter(new ApiInputFilter(), CsrfFilter.class);
        return http.build();
    }
}
