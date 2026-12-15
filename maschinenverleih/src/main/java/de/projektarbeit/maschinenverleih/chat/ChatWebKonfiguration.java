package de.projektarbeit.maschinenverleih.chat;

import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.config.annotation.InterceptorRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

/** Haengt die {@link ChatDrossel} vor alle Anfragen an den Hilfe-Assistenten. */
@Configuration
public class ChatWebKonfiguration implements WebMvcConfigurer {

    private final ChatDrossel drossel;

    public ChatWebKonfiguration(ChatDrossel drossel) {
        this.drossel = drossel;
    }

    @Override
    public void addInterceptors(InterceptorRegistry registry) {
        registry.addInterceptor(drossel).addPathPatterns("/chat/**");
    }
}
