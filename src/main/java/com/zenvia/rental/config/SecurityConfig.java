package com.zenvia.rental.config;

import com.zenvia.rental.security.GoogleUserService;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.security.oauth2.client.registration.ClientRegistrationRepository;

import jakarta.servlet.DispatcherType;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;

@Configuration
public class SecurityConfig {
    @Bean
    PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder(12);
    }

    @Bean
    SecurityFilterChain securityFilterChain(HttpSecurity http, GoogleUserService google,
            ObjectProvider<ClientRegistrationRepository> clients) {
        if (clients.getIfAvailable() != null) {
            http.oauth2Login(oauth -> oauth.loginPage("/login")
                    .userInfoEndpoint(info -> info.oidcUserService(google))
                    .defaultSuccessUrl("/dashboard", true)
                    .failureUrl("/login?googleError"));
        }
        http.csrf(csrf -> csrf.ignoringRequestMatchers("/webhooks/razorpay"));
        http.authorizeHttpRequests(requests -> requests
                .requestMatchers(org.springframework.http.HttpMethod.POST, "/webhooks/razorpay").permitAll()
                .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                .requestMatchers("/", "/css/**", "/register/customer", "/register/owner", "/login").permitAll()
                .requestMatchers("/dashboard").authenticated()
                .requestMatchers(org.springframework.http.HttpMethod.GET, "/shops/*", "/vehicles/*", "/media/*",
                        "/vehicles/*/availability", "/vehicles/*/quote", "/js/calendar.js", "/js/countdown.js",
                        "/js/checkout.js", "/js/site.js", "/images/*").permitAll()
                .requestMatchers("/verify/**").hasAnyRole("CUSTOMER", "SHOP_OWNER")
                .requestMatchers("/customer/**").hasRole("CUSTOMER")
                .requestMatchers("/owner/**").hasRole("SHOP_OWNER")
                .requestMatchers("/admin/**").hasRole("ADMIN")
                .anyRequest().denyAll())
            .formLogin(login -> login
                .loginPage("/login")
                .usernameParameter("email")
                .defaultSuccessUrl("/dashboard", true)
                .failureUrl("/login?error"))
            .logout(logout -> logout.logoutSuccessUrl("/login?logout"));
        return http.build();
    }
}
