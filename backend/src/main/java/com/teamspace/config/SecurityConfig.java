package com.teamspace.config;
import com.teamspace.security.JwtAuthenticationFilter;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.*;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.*;
import java.util.*;
@Configuration
public class SecurityConfig {
 private final JwtAuthenticationFilter filter;
 @Value("${teamspace.cors.allowed-origins}") private String origins;
 public SecurityConfig(JwtAuthenticationFilter filter){this.filter=filter;}
 @Bean SecurityFilterChain chain(HttpSecurity http)throws Exception{
  return http.csrf(c->c.disable()).cors(Customizer.withDefaults())
   .headers(h->h.frameOptions(f->f.deny()).contentTypeOptions(Customizer.withDefaults()).httpStrictTransportSecurity(s->s.includeSubDomains(true).maxAgeInSeconds(31536000)))
   .sessionManagement(s->s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
   .authorizeHttpRequests(a->a.requestMatchers("/api/auth/**","/api/invitations/preview","/api/invitations/register-and-accept","/actuator/health").permitAll()
    .requestMatchers(HttpMethod.OPTIONS,"/**").permitAll().anyRequest().authenticated())
   .addFilterBefore(filter,UsernamePasswordAuthenticationFilter.class).build();
 }

@Bean
CorsConfigurationSource cors() {
    CorsConfiguration c = new CorsConfiguration();

    c.setAllowedOrigins(
        Arrays.stream(origins.split(","))
            .map(String::trim)
            .filter(origin -> !origin.isEmpty())
            .toList()
    );

    c.setAllowedMethods(
        List.of("GET", "POST", "PATCH", "PUT", "DELETE", "OPTIONS")
    );

    c.setAllowedHeaders(List.of("*"));
    c.setAllowCredentials(true);
    c.setMaxAge(3600L);

    UrlBasedCorsConfigurationSource source =
        new UrlBasedCorsConfigurationSource();

    source.registerCorsConfiguration("/**", c);

    return source;
}

 @Bean PasswordEncoder encoder(){return new BCryptPasswordEncoder(12);}
}
