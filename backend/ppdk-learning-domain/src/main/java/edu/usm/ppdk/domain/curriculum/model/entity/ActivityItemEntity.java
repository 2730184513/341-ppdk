package edu.usm.ppdk.domain.curriculum.model.entity;

import edu.usm.ppdk.domain.curriculum.model.valobj.ActivityChoiceVO;
import java.util.List;

public sealed interface ActivityItemEntity permits SelectItemEntity, OrderItemEntity {
    String id();
    String instruction();
    String instructionAudioUrl();
    String type();
    List<ActivityChoiceVO> options();
}
