package com.zincoid.nullbot.api.exception;

/**
 * 宿主与插件共享的运行时异常，通过 {@link Kind} 分类。异常说明可能直接展示给用户。
 * <p>Runtime exception shared by the host and plugins. Users may see the message.</p>
 */
public final class BotException extends RuntimeException {

    private final Kind kind;

    private BotException(Kind kind, String message, Throwable cause) {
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
     * 构造「输入无效」异常。
     * <p>Creates an exception for invalid input.</p>
     *
     * @param message why the input is invalid
     * @return a new {@link Kind#INVALID} exception
     */
    public static BotException invalid(String message) {
        return new BotException(Kind.INVALID, message, null);
    }

    /**
     * 构造「输入无效」异常并保留原因。
     * <p>Preserves the cause of an input validation failure.</p>
     *
     * @param message why the input is invalid
     * @param cause   the original failure
     * @return a new {@link Kind#INVALID} exception
     */
    public static BotException invalid(String message, Throwable cause) {
        return new BotException(Kind.INVALID, message, cause);
    }

    /**
     * 构造「资源不存在」异常。
     * <p>Creates an exception for a missing resource.</p>
     *
     * @param message which resource was not found
     * @return a new {@link Kind#NOT_FOUND} exception
     */
    public static BotException notFound(String message) {
        return new BotException(Kind.NOT_FOUND, message, null);
    }

    /**
     * 构造「资源不存在」异常并保留原因。
     * <p>Preserves the cause of a failed resource lookup.</p>
     *
     * @param message which resource was not found
     * @param cause   the original failure
     * @return a new {@link Kind#NOT_FOUND} exception
     */
    public static BotException notFound(String message, Throwable cause) {
        return new BotException(Kind.NOT_FOUND, message, cause);
    }

    /**
     * 构造「状态或唯一性冲突」异常。
     * <p>Creates an exception for a state or uniqueness conflict.</p>
     *
     * @param message what caused the conflict
     * @return a new {@link Kind#CONFLICT} exception
     */
    public static BotException conflict(String message) {
        return new BotException(Kind.CONFLICT, message, null);
    }

    /**
     * 构造「状态或唯一性冲突」异常并保留原因。
     * <p>Preserves the cause of a state or uniqueness conflict.</p>
     *
     * @param message what caused the conflict
     * @param cause   the original failure
     * @return a new {@link Kind#CONFLICT} exception
     */
    public static BotException conflict(String message, Throwable cause) {
        return new BotException(Kind.CONFLICT, message, cause);
    }

    /**
     * 构造「依赖或服务不可用」异常。
     * <p>Creates an exception for an unavailable service or dependency.</p>
     *
     * @param message which service or dependency is unavailable
     * @return a new {@link Kind#UNAVAILABLE} exception
     */
    public static BotException unavailable(String message) {
        return new BotException(Kind.UNAVAILABLE, message, null);
    }

    /**
     * 构造「依赖或服务不可用」异常并保留原因。
     * <p>Preserves the cause of service or dependency unavailability.</p>
     *
     * @param message which service or dependency is unavailable
     * @param cause   the original failure
     * @return a new {@link Kind#UNAVAILABLE} exception
     */
    public static BotException unavailable(String message, Throwable cause) {
        return new BotException(Kind.UNAVAILABLE, message, cause);
    }

    /**
     * 构造「外部调用失败」异常。
     * <p>Creates an exception for a failed external call.</p>
     *
     * @param message which external call failed
     * @return a new {@link Kind#EXTERNAL} exception
     */
    public static BotException external(String message) {
        return new BotException(Kind.EXTERNAL, message, null);
    }

    /**
     * 构造「外部调用失败」异常并保留原因。
     * <p>Preserves the cause of a failed external call.</p>
     *
     * @param message which external call failed
     * @param cause   the original failure
     * @return a new {@link Kind#EXTERNAL} exception
     */
    public static BotException external(String message, Throwable cause) {
        return new BotException(Kind.EXTERNAL, message, cause);
    }

    /**
     * 构造「内部故障」异常。
     * <p>Creates an exception for an internal failure.</p>
     *
     * @param message a description of the internal failure
     * @return a new {@link Kind#INTERNAL} exception
     */
    public static BotException internal(String message) {
        return new BotException(Kind.INTERNAL, message, null);
    }

    /**
     * 构造「内部故障」异常并保留原因。
     * <p>Preserves the cause of an internal failure.</p>
     *
     * @param message a description of the internal failure
     * @param cause   the original failure
     * @return a new {@link Kind#INTERNAL} exception
     */
    public static BotException internal(String message, Throwable cause) {
        return new BotException(Kind.INTERNAL, message, cause);
    }

    /**
     * 异常分类。
     * <p>Failure categories for {@link BotException}.</p>
     */
    public enum Kind {

        /**
         * 参数或输入不符合要求。
         * <p>An argument or input is invalid.</p>
         */
        INVALID,

        /**
         * 请求的资源不存在。
         * <p>The requested resource does not exist.</p>
         */
        NOT_FOUND,

        /**
         * 操作与当前状态或唯一性约束冲突。
         * <p>The operation conflicts with the current state or a uniqueness constraint.</p>
         */
        CONFLICT,

        /**
         * 所需的服务或依赖不可用。
         * <p>A required service or dependency is unavailable.</p>
         */
        UNAVAILABLE,

        /**
         * 调用外部依赖时发生错误。
         * <p>A call to an external dependency failed.</p>
         */
        EXTERNAL,

        /**
         * 宿主或插件内部发生故障。
         * <p>The host or a plugin failed internally.</p>
         */
        INTERNAL
    }
}
