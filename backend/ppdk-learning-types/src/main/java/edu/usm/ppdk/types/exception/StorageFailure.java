package edu.usm.ppdk.types.exception;

/** Classifies port failures. Keep SQLSTATE and framework exceptions in the internal cause chain. */
public final class StorageFailure extends RuntimeException {
    public enum Kind { RETRYABLE, UNAVAILABLE, CONFLICT, OTHER }
    public enum ConflictTarget { UNSPECIFIED, CONTEXT_ID, ACTIVE_CONTEXT, ATTEMPT_ID }
    private final Kind kind;
    private final ConflictTarget conflictTarget;

    public StorageFailure(Kind kind, Throwable cause) {
        this(kind, ConflictTarget.UNSPECIFIED, cause);
    }

    public StorageFailure(Kind kind, ConflictTarget conflictTarget, Throwable cause) {
        super("Storage operation failed", cause);
        this.kind = kind;
        this.conflictTarget = conflictTarget;
    }

    public Kind kind() { return kind; }
    public ConflictTarget conflictTarget() { return conflictTarget; }
}
