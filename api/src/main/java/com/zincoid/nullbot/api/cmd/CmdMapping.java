package com.zincoid.nullbot.api.cmd;

import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/**
 * 声明 {@link Cmd} 的主名和别名。缺少映射、名称无效或与其他指令冲突时，整批注册失败。
 * <p>A missing mapping, invalid name or conflict with another command rejects the entire batch.</p>
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
public @interface CmdMapping {

    /**
     * 首项为主名，其余为别名。每项均不得为空白，长度上限为 {@value Cmd#MAX_NAME_LENGTH} 个 UTF-16 代码单元。
     * <p>The first name is canonical. It and each alias must be nonblank and at most
     * {@value Cmd#MAX_NAME_LENGTH} UTF-16 code units long.</p>
     */
    String[] value();
}
