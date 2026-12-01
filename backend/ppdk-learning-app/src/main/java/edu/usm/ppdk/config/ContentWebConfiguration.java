package edu.usm.ppdk.config;

import org.springframework.boot.web.server.MimeMappings;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.server.servlet.ConfigurableServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import java.util.Map;

/** The container defaults to audio/x-wav for WAV. The HTTP content type must match the asset contract. */
@Configuration(proxyBeanMethods = false)
public class ContentWebConfiguration {
    @Bean
    WebServerFactoryCustomizer<ConfigurableServletWebServerFactory> contentMimeTypes() {
        return factory -> factory.addMimeMappings(new MimeMappings(Map.of("wav", "audio/wav")));
    }
}
