package com.zincoid.nullbot.api.model;

/**
 * 宿主记录的用户名称与权限。
 * <p>User name and permissions recorded by the host.</p>
 *
 * @param id                   the platform user id
 * @param name                 the nickname
 * @param access               the access level
 * @param privateCmdEnabled    whether private commands are enabled
 * @param privateAiChatEnabled whether private AI chat is enabled
 */
public record UserView(
        String id, String name, Access access,
        boolean privateCmdEnabled, boolean privateAiChatEnabled
) {
}
