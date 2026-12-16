package edu.usm.ppdk.config;

import edu.usm.ppdk.domain.curriculum.adapter.repository.IActivityVersionRepository;
import edu.usm.ppdk.domain.curriculum.adapter.repository.IPlanRepository;
import edu.usm.ppdk.domain.curriculum.service.impl.CurriculumServiceImpl;
import edu.usm.ppdk.domain.identity.adapter.port.IStudentQueryPort;
import edu.usm.ppdk.domain.identity.adapter.repository.IStudentProfileRepository;
import edu.usm.ppdk.domain.identity.service.impl.IdentityPolicyImpl;
import edu.usm.ppdk.domain.identity.service.impl.StudentServiceImpl;
import edu.usm.ppdk.infrastructure.adapter.port.ActivityDefinitionCodec;
import edu.usm.ppdk.infrastructure.adapter.port.ContentDefinitionPort;
import edu.usm.ppdk.infrastructure.adapter.port.ContentResourceVerifier;
import edu.usm.ppdk.infrastructure.adapter.repository.ActivityVersionRepository;
import edu.usm.ppdk.infrastructure.adapter.repository.PlanRepository;
import edu.usm.ppdk.infrastructure.adapter.repository.StudentProfileRepository;
import edu.usm.ppdk.infrastructure.dao.ICurriculumDao;
import edu.usm.ppdk.infrastructure.dao.IStudentDao;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;
import java.time.Clock;

@Configuration(proxyBeanMethods=false)
@Profile("db")
public class CurriculumConfiguration {
    @Bean public ActivityDefinitionCodec activityDefinitionCodec(){return new ActivityDefinitionCodec();}
    @Bean public ContentResourceVerifier contentResourceVerifier(){return new ContentResourceVerifier(getClass().getClassLoader());}
    @Bean public ContentDefinitionPort contentDefinitionPort(ActivityDefinitionCodec codec, ContentResourceVerifier verifier){
        return new ContentDefinitionPort(codec,verifier);
    }
    @Bean public StudentProfileRepository studentProfiles(IStudentDao dao){return new StudentProfileRepository(dao);}
    @Bean public StudentServiceImpl studentService(IStudentProfileRepository profiles,Clock clock){return new StudentServiceImpl(profiles,clock);}
    @Bean public IdentityPolicyImpl identityPolicy(IStudentProfileRepository profiles,IStudentQueryPort queries){return new IdentityPolicyImpl(profiles,queries);}
    @Bean public ActivityVersionRepository activityVersions(ICurriculumDao dao,ActivityDefinitionCodec codec){return new ActivityVersionRepository(dao,codec);}
    @Bean public PlanRepository learningPlans(ICurriculumDao dao){return new PlanRepository(dao);}
    @Bean public CurriculumServiceImpl curriculumService(IPlanRepository plans,IActivityVersionRepository activities,Clock clock){return new CurriculumServiceImpl(plans,activities,clock);}
}
