package edu.usm.ppdk.infrastructure.dao;

import edu.usm.ppdk.types.exception.StorageFailure;
import java.sql.SQLException;
import java.util.function.Supplier;

/** 框架/SQL 失败只在适配层分类，不把技术细节转为 HTTP 文本。 */
public final class RepositoryCalls {
    private RepositoryCalls() { }

    public static <T> T run(Supplier<T> operation) {
        return run(operation, StorageFailure.ConflictTarget.UNSPECIFIED);
    }

    public static <T> T run(Supplier<T> operation, StorageFailure.ConflictTarget target) {
        return run(operation,target,null);
    }

    public static <T> T run(Supplier<T> operation, StorageFailure.ConflictTarget target, String expectedConstraint) {
        try {
            return operation.get();
        } catch (RuntimeException failure) {
            for (Throwable cause = failure; cause != null; cause = cause.getCause()) {
                if (cause instanceof SQLException sql) {
                    String state = sql.getSQLState();
                    var kind = switch (state == null ? "" : state) {
                        case "40P01", "40001", "55P03" -> StorageFailure.Kind.RETRYABLE;
                        case "40003", "53300", "57P01", "57P02", "57P03", "57014" -> StorageFailure.Kind.UNAVAILABLE;
                        case "23505" -> StorageFailure.Kind.CONFLICT;
                        default -> state != null && state.startsWith("08") ? StorageFailure.Kind.UNAVAILABLE : StorageFailure.Kind.OTHER;
                    };
                    boolean identified=kind==StorageFailure.Kind.CONFLICT && (expectedConstraint==null || expectedConstraint.equals(constraint(sql)));
                    throw new StorageFailure(kind, identified ? target : StorageFailure.ConflictTarget.UNSPECIFIED, failure);
                }
            }
            throw new StorageFailure(StorageFailure.Kind.OTHER, failure);
        }
    }
    private static String constraint(SQLException sql) {
        // PostgreSQL驱动仅App runtime引入；读取结构化诊断，不解析本地化错误文字或泄露供应商对象。
        try {
            Object diagnostic=sql.getClass().getMethod("getServerErrorMessage").invoke(sql);
            return diagnostic==null?null:(String)diagnostic.getClass().getMethod("getConstraint").invoke(diagnostic);
        } catch(ReflectiveOperationException|ClassCastException unsupported) {return null;}
    }
}
