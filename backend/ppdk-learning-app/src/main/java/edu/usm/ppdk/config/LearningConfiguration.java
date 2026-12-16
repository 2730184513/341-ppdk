package edu.usm.ppdk.config;

import edu.usm.ppdk.domain.learning.adapter.port.ILearningBundlePort;
import edu.usm.ppdk.domain.learning.adapter.repository.ILearningContextRepository;
import edu.usm.ppdk.domain.learning.service.impl.LearningContextServiceImpl;
import edu.usm.ppdk.domain.learning.service.impl.*;
import edu.usm.ppdk.domain.learning.service.IEvidenceValidationService;
import edu.usm.ppdk.domain.learning.service.IItemEvidenceValidator;
import edu.usm.ppdk.domain.learning.adapter.repository.IAttemptRepository;
import edu.usm.ppdk.infrastructure.adapter.repository.AttemptRepository;
import edu.usm.ppdk.infrastructure.dao.IAttemptDao;
import edu.usm.ppdk.infrastructure.dao.IProgressDao;
import edu.usm.ppdk.infrastructure.adapter.port.*;
import edu.usm.ppdk.infrastructure.adapter.repository.LearningContextRepository;
import edu.usm.ppdk.infrastructure.dao.ILearningContextDao;
import org.springframework.context.annotation.*;
import java.time.Clock;
import java.util.List;

@Configuration(proxyBeanMethods=false)
@Profile("db")
public class LearningConfiguration {
    @Bean public LearningBundlePort learningBundlePort(ActivityDefinitionCodec codec, ContentResourceVerifier verifier) {
        return new LearningBundlePort(codec, verifier);
    }
    @Bean public LearningContextRepository learningContexts(ILearningContextDao dao,ILearningBundlePort bundles) {
        return new LearningContextRepository(dao,bundles);
    }
    @Bean public LearningContextServiceImpl learningContextService(ILearningContextRepository contexts,ILearningBundlePort bundles,Clock clock) {
        return new LearningContextServiceImpl(contexts,bundles,clock);
    }
    @Bean public AttemptDocumentPort attemptDocumentPort() {return new AttemptDocumentPort();}
    @Bean public IItemEvidenceValidator selectOneEvidenceValidator() {return new SelectOneEvidenceValidator();}
    @Bean public IItemEvidenceValidator orderStepsEvidenceValidator() {return new OrderStepsEvidenceValidator();}
    @Bean public EvidenceValidatorRegistry evidenceValidators(List<IItemEvidenceValidator> validators) {return new EvidenceValidatorRegistry(validators);}
    @Bean public EvidenceValidationServiceImpl evidenceValidationService(EvidenceValidatorRegistry validators) {return new EvidenceValidationServiceImpl(validators);}
    @Bean public AttemptRepository attempts(IAttemptDao dao,AttemptDocumentPort documents,ILearningBundlePort bundles) {return new AttemptRepository(dao,documents,bundles);}
    @Bean public ProgressQueryPort progressQueries(IProgressDao dao,AttemptRepository attempts,AttemptDocumentPort documents) {return new ProgressQueryPort(dao,attempts,documents);}
    @Bean public AttemptServiceImpl attemptService(IAttemptRepository attempts,IEvidenceValidationService validation,Clock clock) {return new AttemptServiceImpl(attempts,validation,clock);}
}
