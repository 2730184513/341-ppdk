package edu.usm.ppdk.api.dto;
import java.util.*;
/** 内部输入载体，不整体序列化为HTTP；严格文档形状/联合体由文档端口解码。 */
public record AttemptDocumentRequestDTO(Map<String,Object> document) {
    public AttemptDocumentRequestDTO {document=Collections.unmodifiableMap(new LinkedHashMap<>(document));}
}
