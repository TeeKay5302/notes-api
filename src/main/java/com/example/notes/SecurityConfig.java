package com.example.notes;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.provisioning.InMemoryUserDetailsManager;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
class SecurityConfig {
    @Bean
    SecurityFilterChain api(HttpSecurity http) throws Exception {
        return http
                .sessionManagement(s -> s.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                // Cross-origin forms cannot set this header. Keep cross-origin requests disabled.
                .csrf(c -> c.ignoringRequestMatchers(request ->
                        "1".equals(request.getHeader("X-Notes-Client"))))
                .authorizeHttpRequests(a -> a
                        // Preserve the original status when Tomcat dispatches an error before Basic authentication.
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .anyRequest().authenticated())
                .httpBasic(Customizer.withDefaults())
                .build();
    }

    @Bean
    InMemoryUserDetailsManager demoUsers() {
        var users = new InMemoryUserDetailsManager();
        for (String name : new String[]{"alice", "bob", "carol"}) {
            users.createUser(User.withUsername(name).password("{noop}" + name + "-demo")
                    .roles("MEMBER").build());
        }
        return users;
    }
}
