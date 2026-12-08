package edu.usm.ppdk.config;

import edu.usm.ppdk.api.dto.TeacherSeedRequestDTO;
import edu.usm.ppdk.cases.identity.IIdentitySeedCase;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import org.springframework.core.io.ClassPathResource;
import tools.jackson.databind.json.JsonMapper;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** Read the demo password only for the explicit seed command. Ordinary startup and tests do not load secrets or demo seed data. */
@Configuration(proxyBeanMethods = false)
@Profile("db")
public class IdentitySeedConfiguration {
    @Bean
    @ConditionalOnProperty(name = "ppdk.seed.identity", havingValue = "true")
    @org.springframework.core.annotation.Order(10)
    public ApplicationRunner identitySeed(IIdentitySeedCase seeds, Environment environment, javax.sql.DataSource database) {
        return arguments -> {
            DemoSeedGuard.requireOwnedDatabase(environment,database);
            try (var input = new ClassPathResource("seed/identity.json").getInputStream()) {
                Map<?, ?> source = JsonMapper.builder().build().readValue(input, Map.class);
                var requests = new ArrayList<TeacherSeedRequestDTO>();
                for (Object entry : (List<?>) source.get("teachers")) {
                    Map<?, ?> teacher = (Map<?, ?>) entry;
                    requests.add(new TeacherSeedRequestDTO(UUID.fromString((String) teacher.get("id")),
                            (String) teacher.get("username"), environment.getRequiredProperty((String) teacher.get("passwordEnv"))));
                }
                seeds.seedTeachers(requests);
            }
        };
    }
}
