package edu.usm.ppdk.cases.learning;
import edu.usm.ppdk.api.dto.*;
import java.util.UUID;
public interface IAttemptCase {AttemptReceiptResponseDTO receive(CallerSecurityDTO caller,UUID pathId,AttemptDocumentRequestDTO request);}
