package com.zenvia.rental.common;

import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

@ControllerAdvice
public class NavigationAdvice {
    public record Navigation(boolean signedIn) {}

    @ModelAttribute("navigation")
    public Navigation navigation(Authentication authentication) {
        return new Navigation(authentication != null);
    }
}
