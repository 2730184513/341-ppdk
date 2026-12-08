package edu.usm.ppdk.domain.reporting.model.valobj;
import java.util.List;
public record AttemptPageVO(List<AttemptListItemVO> items,int page,int pageSize,long total) {
    public AttemptPageVO {
        items=List.copyOf(items);
        if(page<0 || pageSize<1 || pageSize>50 || items.size()>pageSize || total<items.size())throw new IllegalArgumentException("Invalid stored report page");
    }
}
