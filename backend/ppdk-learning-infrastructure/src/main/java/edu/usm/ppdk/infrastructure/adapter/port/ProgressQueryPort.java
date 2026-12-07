package edu.usm.ppdk.infrastructure.adapter.port;
import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityKeyVO;
import edu.usm.ppdk.domain.learning.model.valobj.AttemptStateVO;
import edu.usm.ppdk.domain.reporting.adapter.port.IProgressQueryPort;
import edu.usm.ppdk.domain.reporting.model.valobj.*;
import edu.usm.ppdk.infrastructure.adapter.repository.AttemptRepository;
import edu.usm.ppdk.infrastructure.dao.*;
import edu.usm.ppdk.types.common.*;
import tools.jackson.databind.json.JsonMapper;
import java.time.Instant;
import java.util.*;

/** Read the report through one SQL projection. Render attempt details from verified, frozen evidence without revalidating it. */
public final class ProgressQueryPort implements IProgressQueryPort {
    private final IProgressDao dao;private final AttemptRepository attempts;private final AttemptDocumentPort documents;
    private final JsonMapper json=JsonMapper.builder().build();
    public ProgressQueryPort(IProgressDao dao,AttemptRepository attempts,AttemptDocumentPort documents){this.dao=dao;this.attempts=attempts;this.documents=documents;}
    public Optional<AttemptDetailVO> detail(TeacherId owner,UUID id){return attempts.detail(owner,id);}
    public ProgressSummaryVO summary(TeacherId owner,StudentId student,ReportFilterVO filter) {
        var p=RepositoryCalls.run(()->dao.summary(owner.value().toString(),student.value().toString(),filter.queryFrom(),filter.queryTo(),filter.activityId()));
        try{return new ProgressSummaryVO(documents.readCounts(p.countsJson()),p.completedCount(),p.finishedWithSkipsCount(),p.endedEarlyCount(),p.rewardCount(),p.latestReceivedAt());}
        catch(RuntimeException invalid){throw new IllegalStateException("Stored report summary is invalid",invalid);}
    }
    public AttemptPageVO list(TeacherId owner,StudentId student,ReportFilterVO filter,int page,int pageSize) {
        var p=RepositoryCalls.run(()->dao.list(owner.value().toString(),student.value().toString(),filter.queryFrom(),filter.queryTo(),filter.activityId(),pageSize,(long)page*pageSize));
        try {
            var items=new ArrayList<AttemptListItemVO>();
            for(Object value:json.readValue(p.itemsJson(),List.class)) {
                var row=(Map<?,?>)value;
                items.add(new AttemptListItemVO(UUID.fromString((String)row.get("attemptId")),new ActivityKeyVO((String)row.get("activityId"),Math.toIntExact(number(row.get("activityVersion")))),
                    AttemptStateVO.valueOf(((String)row.get("state")).toUpperCase(Locale.ROOT)),Instant.parse((String)row.get("occurredAt")),Instant.parse((String)row.get("receivedAt")),
                    number(row.get("activeMs")),documents.readCounts(json.writeValueAsString(row.get("counts")))));
            }
            return new AttemptPageVO(items,page,pageSize,p.total());
        }catch(RuntimeException invalid){throw new IllegalStateException("Stored report page is invalid",invalid);}
    }
    private static long number(Object value){if(!(value instanceof Integer || value instanceof Long))throw new IllegalArgumentException("Invalid stored integer");return ((Number)value).longValue();}
}
