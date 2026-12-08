package edu.usm.ppdk.config;

import edu.usm.ppdk.cases.curriculum.ICurriculumSeedCase;
import org.springframework.boot.ApplicationRunner;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import org.springframework.core.env.Environment;
import tools.jackson.databind.json.JsonMapper;
import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@Configuration(proxyBeanMethods=false)
@Profile("db")
public class ContentSeedConfiguration {
    private static final Logger LOG=LoggerFactory.getLogger(ContentSeedConfiguration.class);
    @Bean
    @ConditionalOnProperty(name="ppdk.seed.content",havingValue="true")
    @org.springframework.core.annotation.Order(30)
    ApplicationRunner seedContent(ICurriculumSeedCase seed,DataSource dataSource,Environment environment){
        return args -> {
            DemoSeedGuard.requireOwnedDatabase(environment,dataSource);
            var mapper=JsonMapper.builder().build();
            try(var input=getClass().getClassLoader().getResourceAsStream("seed/activities.json")){
                if(input==null)throw new IllegalStateException("Content seed resource is missing");
                var source=mapper.readValue(input,Map.class);
                var definitions=((List<?>)source.get("activities")).stream().map(mapper::writeValueAsString).toList();
                boolean dryRun=environment.getProperty("ppdk.seed.content.dry-run",Boolean.class,false);
                int count=seed.seedContent(definitions,dryRun);LOG.info("Content seed checkedDefinitions={} dryRun={}",count,dryRun);
            }
        };
    }
}
