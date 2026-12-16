package edu.usm.ppdk.config;

import org.springframework.boot.web.server.MimeMappings;
import org.springframework.boot.web.server.WebServerFactoryCustomizer;
import org.springframework.boot.web.server.servlet.ConfigurableServletWebServerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.CacheControl;
import org.springframework.web.servlet.config.annotation.ResourceHandlerRegistry;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;
import java.time.Duration;
import java.util.Map;

/** 容器的 WAV 默认别名是 audio/x-wav；不可变版本化素材按 1 年 immutable 缓存，且与资源合同一致。 */
@Configuration(proxyBeanMethods = false)
public class ContentWebConfiguration implements WebMvcConfigurer {
    @Bean
    WebServerFactoryCustomizer<ConfigurableServletWebServerFactory> contentMimeTypes() {
        return factory -> factory.addMimeMappings(new MimeMappings(Map.of("wav", "audio/wav")));
    }

    @Override
    public void addResourceHandlers(ResourceHandlerRegistry registry) {
        registry.addResourceHandler("/content/**")
                .addResourceLocations("classpath:/static/content/")
                .setCacheControl(CacheControl.maxAge(Duration.ofDays(365)).cachePublic().immutable());
    }
}
