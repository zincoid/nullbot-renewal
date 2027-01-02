package com.zincoid.nullbot.adapter.shiro;

import com.mikuac.shiro.common.utils.ShiroUtils;
import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.dto.action.common.ActionData;
import com.mikuac.shiro.dto.action.common.ActionList;
import com.mikuac.shiro.dto.action.common.ActionRaw;
import com.mikuac.shiro.dto.action.common.MsgId;
import com.mikuac.shiro.dto.action.response.GroupMemberInfoResp;
import com.mikuac.shiro.dto.action.response.MsgResp;
import com.zincoid.nullbot.spi.SpiException;
import com.zincoid.nullbot.spi.model.GroupInfo;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgDetail;
import com.zincoid.nullbot.spi.model.UserInfo;
import com.zincoid.nullbot.spi.port.BotClient;

import java.util.List;

/**
 * Shiro 出站适配器：通过 {@link Bot} 发送消息、查询资料并管理群组。
 * <p>Shiro outbound adapter: uses {@link Bot} for messaging, account lookups and group management.
 */
public class ShiroClient implements BotClient {

    private static final int AVATAR_SIZE = 640;

    private final Bot bot;

    public ShiroClient(Bot bot) {
        this.bot = bot;
    }

    // ════ Messaging ═══════════════

    @Override
    public String sendGroupMsg(String groupId, MsgContent content) {
        ActionData<MsgId> response = bot.sendGroupMsg(num(groupId), ShiroMapper.toShiro(content), false);
        return String.valueOf(required(requiredData(response).getMessageId(), "messageId"));
    }

    @Override
    public String sendPrivateMsg(String userId, MsgContent content) {
        ActionData<MsgId> response = bot.sendPrivateMsg(num(userId), ShiroMapper.toShiro(content), false);
        return String.valueOf(required(requiredData(response).getMessageId(), "messageId"));
    }

    @Override
    public MsgDetail getMsg(String messageId) {
        MsgResp response = requiredData(bot.getMsg((int) num(messageId)));
        var sender = required(response.getSender(), "sender");
        return new MsgDetail(
                messageId,
                String.valueOf(required(response.getUserId(), "userId")),
                required(sender.getNickname(), "nickname"),
                ShiroMapper.fromShiro(required(response.getArrayMsg(), "arrayMsg"))
        );
    }

    @Override
    public void recall(String messageId) {
        check(bot.deleteMsg((int) num(messageId)));
    }

    // ════ Files ═══════════════════

    @Override
    public void sendGroupFile(String groupId, String url, String name) {
        check(bot.uploadGroupFile(num(groupId), url, name));
    }

    @Override
    public void sendPrivateFile(String userId, String url, String name) {
        check(bot.uploadPrivateFile(num(userId), url, name));
    }

    // ════ Poke ════════════════════

    @Override
    public void pokeGroup(String groupId, String userId) {
        check(bot.sendGroupPoke(num(groupId), num(userId)));
    }

    @Override
    public void pokePrivate(String userId) {
        check(bot.sendFriendPoke(num(userId)));
    }

    // ════ Mute ════════════════════

    @Override
    public void mute(String groupId, String userId, int seconds) {
        check(bot.setGroupBan(num(groupId), num(userId), seconds));
    }

    // ════ Info ════════════════════

    @Override
    public UserInfo getLoginInfo() {
        var response = requiredData(bot.getLoginInfo());
        long userId = required(response.getUserId(), "userId");
        return new UserInfo(
                String.valueOf(userId),
                required(response.getNickname(), "nickname"),
                ShiroUtils.getUserAvatar(userId, AVATAR_SIZE)
        );
    }

    @Override
    public UserInfo getUserInfo(String userId) {
        var response = requiredData(bot.getStrangerInfo(num(userId), true));
        long id = required(response.getUserId(), "userId");
        return new UserInfo(
                String.valueOf(id),
                required(response.getNickname(), "nickname"),
                ShiroUtils.getUserAvatar(id, AVATAR_SIZE)
        );
    }

    @Override
    public GroupInfo getGroupInfo(String groupId) {
        var response = requiredData(bot.getGroupInfo(num(groupId), true));
        return new GroupInfo(
                groupId,
                required(response.getGroupName(), "groupName")
        );
    }

    @Override
    public List<UserInfo> getGroupMembers(String groupId) {
        ActionList<GroupMemberInfoResp> response = bot.getGroupMemberList(num(groupId));
        checkCode(response == null ? null : response.getRetCode());
        return required(response.getData(), "data").stream()
                .map(member -> {
                    long userId = required(member.getUserId(), "userId");
                    return new UserInfo(
                            String.valueOf(userId),
                            required(member.getNickname(), "nickname"),
                            ShiroUtils.getUserAvatar(userId, AVATAR_SIZE)
                    );
                })
                .toList();
    }

    // ════ Helpers ═════════════════

    private static long num(String id) {
        try {
            return Long.parseLong(id);
        } catch (NumberFormatException e) {
            throw SpiException.invalid("Malformed id: " + id, e);
        }
    }

    private static <T> T required(T value, String name) {
        if (value == null) throw SpiException.failure("Missing value: " + name);
        return value;
    }

    private static <T> T requiredData(ActionData<T> response) {
        checkCode(response == null ? null : response.getRetCode());
        return required(response.getData(), "data");
    }

    private static void check(ActionRaw response) {
        checkCode(response == null ? null : response.getRetCode());
    }

    private static void checkCode(Integer retCode) {
        if (retCode == null || retCode != 0) {
            throw SpiException.failure("Call failed: retCode=" + retCode);
        }
    }
}
