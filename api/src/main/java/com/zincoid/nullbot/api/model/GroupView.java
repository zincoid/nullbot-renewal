package com.zincoid.nullbot.api.model;

/**
 * 宿主记录的群名称与权限。
 * <p>Group name and permissions recorded by the host.</p>
 *
 * @param id            the platform group id
 * @param name          the group name
 * @param access        the access level
 * @param cmdEnabled    whether commands are enabled
 * @param aiChatEnabled whether AI chat is enabled
 */
public record GroupView(
        String id, String name, Access access,
        boolean cmdEnabled, boolean aiChatEnabled
) {
}
