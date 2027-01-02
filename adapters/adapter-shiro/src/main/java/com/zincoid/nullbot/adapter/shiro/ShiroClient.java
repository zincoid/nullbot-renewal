package com.zincoid.nullbot.adapter.shiro;

import com.mikuac.shiro.common.utils.ShiroUtils;
import com.mikuac.shiro.core.Bot;
import com.mikuac.shiro.dto.action.common.ActionData;
import com.mikuac.shiro.dto.action.common.ActionList;
import com.mikuac.shiro.dto.action.common.ActionRaw;
import com.mikuac.shiro.dto.action.common.MsgId;
import com.mikuac.shiro.dto.action.response.GroupInfoResp;
import com.mikuac.shiro.dto.action.response.GroupMemberInfoResp;
import com.mikuac.shiro.dto.action.response.LoginInfoResp;
import com.mikuac.shiro.dto.action.response.MsgResp;
import com.mikuac.shiro.dto.action.response.StrangerInfoResp;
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
        ActionData<MsgId> response = bot.sendGroupMsg(
                parseId(groupId), ShiroMapper.toShiro(content), false);
        return String.valueOf(required(requiredData(response).getMessageId(), "messageId"));
    }

    @Override
    public String sendPrivateMsg(String userId, MsgContent content) {
        ActionData<MsgId> response = bot.sendPrivateMsg(
                parseId(userId), ShiroMapper.toShiro(content), false);
        return String.valueOf(required(requiredData(response).getMessageId(), "messageId"));
    }

    @Override
    public MsgDetail getMsg(String messageId) {
        MsgResp response = requiredData(bot.getMsg((int) parseId(messageId)));
        MsgResp.Sender sender = required(response.getSender(), "sender");
        return new MsgDetail(
                messageId,
                String.valueOf(required(response.getUserId(), "userId")),
                required(sender.getNickname(), "nickname"),
                ShiroMapper.fromShiro(required(response.getArrayMsg(), "arrayMsg"))
        );
    }

    @Override
    public void recall(String messageId) {
        checkResponse(bot.deleteMsg((int) parseId(messageId)));
    }

    // ════ Files ═══════════════════

    @Override
    public void sendGroupFile(String groupId, String url, String name) {
        checkResponse(bot.uploadGroupFile(parseId(groupId), url, name));
    }

    @Override
    public void sendPrivateFile(String userId, String url, String name) {
        checkResponse(bot.uploadPrivateFile(parseId(userId), url, name));
    }

    // ════ Poke ════════════════════

    @Override
    public void pokeGroup(String groupId, String userId) {
        checkResponse(bot.sendGroupPoke(parseId(groupId), parseId(userId)));
    }

    @Override
    public void pokePrivate(String userId) {
        checkResponse(bot.sendFriendPoke(parseId(userId)));
    }

    // ════ Mute ════════════════════

    @Override
    public void mute(String groupId, String userId, int seconds) {
        checkResponse(bot.setGroupBan(parseId(groupId), parseId(userId), seconds));
    }

    // ════ Info ════════════════════

    @Override
    public UserInfo getLoginInfo() {
        LoginInfoResp response = requiredData(bot.getLoginInfo());
        return toUserInfo(response.getUserId(), response.getNickname());
    }

    @Override
    public UserInfo getUserInfo(String userId) {
        StrangerInfoResp response = requiredData(bot.getStrangerInfo(parseId(userId), true));
        return toUserInfo(response.getUserId(), response.getNickname());
    }

    @Override
    public GroupInfo getGroupInfo(String groupId) {
        GroupInfoResp response = requiredData(bot.getGroupInfo(parseId(groupId), true));
        return toGroupInfo(response.getGroupId(), response.getGroupName());
    }

    @Override
    public List<UserInfo> getGroupMembers(String groupId) {
        ActionList<GroupMemberInfoResp> response = bot.getGroupMemberList(parseId(groupId));
        checkRetCode(response == null ? null : response.getRetCode());
        return required(response.getData(), "data").stream()
                .map(member -> toUserInfo(member.getUserId(), member.getNickname()))
                .toList();
    }

    // ════ Helpers ═════════════════

    private static UserInfo toUserInfo(Long userId, String nickname) {
        long id = required(userId, "userId");
        return new UserInfo(
                String.valueOf(id),
                required(nickname, "nickname"),
                ShiroUtils.getUserAvatar(id, AVATAR_SIZE)
        );
    }

    private static GroupInfo toGroupInfo(Long groupId, String groupName) {
        long id = required(groupId, "groupId");
        return new GroupInfo(
                String.valueOf(id),
                required(groupName, "groupName")
        );
    }

    private static long parseId(String id) {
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
        checkRetCode(response == null ? null : response.getRetCode());
        return required(response.getData(), "data");
    }

    private static void checkResponse(ActionRaw response) {
        checkRetCode(response == null ? null : response.getRetCode());
    }

    private static void checkRetCode(Integer retCode) {
        if (retCode == null || retCode != 0) {
            throw SpiException.failure("Call failed: retCode=" + retCode);
        }
    }
}
