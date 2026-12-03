package edu.usm.ppdk.domain.identity.model.valobj;

import java.util.List;

public record StudentPageVO(List<OwnedStudentSnapshotVO> items, int page, int pageSize, long total) {
    public StudentPageVO { items = List.copyOf(items); }
}
