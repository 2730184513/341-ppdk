package edu.usm.ppdk.cases.curriculum.impl;

import edu.usm.ppdk.cases.common.CaseTransactions;
import edu.usm.ppdk.cases.curriculum.ICurriculumSeedCase;
import edu.usm.ppdk.domain.curriculum.adapter.port.IContentDefinitionPort;
import edu.usm.ppdk.domain.curriculum.adapter.repository.IActivityImportRepository;
import edu.usm.ppdk.domain.curriculum.adapter.repository.IActivityVersionRepository;
import edu.usm.ppdk.types.exception.BusinessException;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Service;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;

@Service
@Profile("db")
public final class CurriculumSeedCaseImpl implements ICurriculumSeedCase {
    private final CaseTransactions transactions;
    private final IContentDefinitionPort content;
    private final IActivityImportRepository imports;
    private final IActivityVersionRepository versions;
    private final Clock clock;
    public CurriculumSeedCaseImpl(CaseTransactions transactions,IContentDefinitionPort content,IActivityImportRepository imports,
                                   IActivityVersionRepository versions,Clock clock) {
        this.transactions=transactions;this.content=content;this.imports=imports;this.versions=versions;this.clock=clock;
    }
    public int seedContent(List<String> definitions,boolean dryRun) {
        return transactions.execute(() -> {
            var decoded=definitions.stream().map(content::decodeAndVerify).toList();
            var batch=new java.util.HashMap<edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO,String>();
            for(var value:decoded) {
                var prior=batch.putIfAbsent(value.key(),value.digest());
                if(prior!=null && !prior.equals(value.digest())) {
                    throw new BusinessException("CONTENT_VERSION_CONFLICT","Seed batch repeats a version with different content");
                }
            }
            for(var value:decoded) {
                var before=versions.findByKey(value.key());
                if(before.isPresent() && !before.get().digest().equals(value.digest())) {
                    throw new BusinessException("CONTENT_VERSION_CONFLICT","Existing content version has different immutable content");
                }
                if(!dryRun)imports.insertImmutable(value,clock.instant().truncatedTo(ChronoUnit.MILLIS));
            }
            return decoded.size();
        });
    }
}
