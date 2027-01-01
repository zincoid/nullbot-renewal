package com.zincoid.nullbot.spi;

/**
 * 协议层异常，通过 {@link Kind} 分类。异常说明可能直接展示给用户。
 * <p>Protocol exception classified by {@link Kind}. Users may see the message.</p>
 */
public class SpiException extends RuntimeException {

    private final Kind kind;

    /**
     * 使用默认分类 {@link Kind#FAILURE} 创建异常。
     * <p>Creates a protocol call failure without a cause.</p>
     *
     * @param message a description of the failed call
     */
    public SpiException(String message) {
        this(Kind.FAILURE, message, null);
    }

    /**
     * 使用默认分类 {@link Kind#FAILURE} 创建异常并保留原因。
     * <p>Creates a protocol call failure with the supplied cause.</p>
     *
     * @param message a description of the failed call
     * @param cause   the original failure, or {@code null} if unknown
     */
    public SpiException(String message, Throwable cause) {
        this(Kind.FAILURE, message, cause);
    }

    /**
     * 供工厂方法和适配器子类指定异常分类。
     * <p>Lets factories and adapter subclasses specify the failure category.</p>
     *
     * @param kind    the category returned by {@link #kind()}
     * @param message a description of the failure
     * @param cause   the original failure, or {@code null} if unknown
     */
    protected SpiException(Kind kind, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
    }

    /**
     * 返回异常分类。
     * <p>Returns the failure category.</p>
     *
     * @return the assigned {@link Kind}
     */
    public Kind kind() {
        return kind;
    }

    /**
     * 构造「操作不受支持」异常，说明中包含操作名。
     * <p>Identifies the operation the adapter does not support.</p>
     *
     * @param operation the operation name, such as {@code sendGroupMsg}
     * @return a new {@link Kind#UNSUPPORTED} exception
     */
    public static SpiException unsupported(String operation) {
        return new SpiException(Kind.UNSUPPORTED, "Operation not supported: " + operation, null);
    }

    /**
     * 构造「参数无效」异常。
     * <p>Creates an exception for an invalid argument.</p>
     *
     * @param message why the argument is invalid
     * @return a new {@link Kind#INVALID} exception
     */
    public static SpiException invalid(String message) {
        return new SpiException(Kind.INVALID, message, null);
    }

    /**
     * 构造「参数无效」异常并保留原因。
     * <p>Preserves the cause of an argument validation failure.</p>
     *
     * @param message why the argument is invalid
     * @param cause   the original failure, or {@code null} if unknown
     * @return a new {@link Kind#INVALID} exception
     */
    public static SpiException invalid(String message, Throwable cause) {
        return new SpiException(Kind.INVALID, message, cause);
    }

    /**
     * 构造「协议调用失败」异常。
     * <p>Creates an exception for a failed protocol call.</p>
     *
     * @param message a description of the failed call
     * @return a new {@link Kind#FAILURE} exception
     */
    public static SpiException failure(String message) {
        return new SpiException(Kind.FAILURE, message, null);
    }

    /**
     * 构造「协议调用失败」异常并保留原因。
     * <p>Preserves the cause of a failed protocol call.</p>
     *
     * @param message a description of the failed call
     * @param cause   the original failure, or {@code null} if unknown
     * @return a new {@link Kind#FAILURE} exception
     */
    public static SpiException failure(String message, Throwable cause) {
        return new SpiException(Kind.FAILURE, message, cause);
    }

    /**
     * 异常分类。
     * <p>Failure categories for {@link SpiException}.</p>
     */
    public enum Kind {

        /**
         * 当前适配器不支持该操作。
         * <p>The adapter does not support the requested operation.</p>
         */
        UNSUPPORTED,

        /**
         * 参数缺失或无效。
         * <p>An argument is missing or invalid.</p>
         */
        INVALID,

        /**
         * 协议调用失败，两个公开构造器默认使用此分类。
         * <p>A protocol call failed. Both public constructors use this category by default.</p>
         */
        FAILURE
    }
}
