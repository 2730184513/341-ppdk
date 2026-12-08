package edu.usm.ppdk.config;

import edu.usm.ppdk.api.dto.StudentSeedRequestDTO;
import edu.usm.ppdk.cases.identity.IStudentSeedCase;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import tools.jackson.databind.json.JsonMapper;
import javax.sql.DataSource;
import java.util.List;
import java.util.Map;

@Configuration(proxyBeanMethods=false)
@Profile("db")
public class StudentSeedConfiguration {
    @Bean
    @Order(20)
    @ConditionalOnProperty(name="ppdk.seed.students",havingValue="true")
    ApplicationRunner seedStudents(IStudentSeedCase seed,DataSource database,Environment environment) {
        return arguments -> {
            DemoSeedGuard.requireOwnedDatabase(environment,database);
            var mapper=JsonMapper.builder().build();
            try(var input=getClass().getClassLoader().getResourceAsStream("seed/identity.json")) {
                if(input==null)throw new IllegalStateException("Identity seed resource is missing");
                var source=mapper.readValue(input,Map.class);
                var students=((List<?>)source.get("students")).stream().map(s -> mapper.convertValue(s,StudentSeedRequestDTO.class)).toList();
                boolean dryRun=environment.getProperty("ppdk.seed.students.dry-run",Boolean.class,false);
                int count=seed.seedStudents(students,dryRun);
                org.slf4j.LoggerFactory.getLogger(StudentSeedConfiguration.class).info("Student seed checkedDefinitions={} dryRun={}",count,dryRun);
            }
        };
    }
}
