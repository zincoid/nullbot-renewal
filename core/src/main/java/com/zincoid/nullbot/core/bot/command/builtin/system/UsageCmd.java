package com.zincoid.nullbot.core.bot.command.builtin.system;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdMapping;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.render.ImageData;
import com.zincoid.nullbot.api.render.layout.SvgText;
import com.zincoid.nullbot.api.util.MimeUtils;
import com.zincoid.nullbot.core.module.usage.CmdUsageService;
import com.zincoid.nullbot.core.platform.render.JteSvgRenderer;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.event.PrivateMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.UserInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Locale;
import java.util.Map;

/**
 * 用量指令：渲染当前用户的历史指令用量卡片。
 * <p>Usage command: renders the all-time command usage card of the current user.</p>
 */
@Slf4j
@CmdMapping({"Usage", "用量"})
@Component
@RequiredArgsConstructor
public class UsageCmd implements Cmd {

    private static final int MAX_AVATAR_BYTES = 5 * 1024 * 1024;

    private final CmdUsageService cmdUsageService;
    private final JteSvgRenderer renderer;
    private final HttpService http;

    // ════ Run ═════════════════════

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        handle(ctx, event.userId());
    }

    @Override
    public void run(CmdContext ctx, PrivateMsgEvent event, CmdArgs args) {
        handle(ctx, event.userId());
    }

    private void handle(CmdContext ctx, String userId) {
        long total = cmdUsageService.total(userId);
        UserInfo info = userInfo(ctx, userId);
        byte[] avatar = info == null ? null : avatar(info);
        String nickname = info == null ? null : info.nickname();
        byte[] png = renderCard(avatar, nickname, userId, total);
        ctx.send(MsgContent.builder()
                .imageBase64(png)
                .build());
        log.info("Usage sent: user={}, count={}", userId, total);
    }

    // ════ Helpers ═════════════════

    private byte[] renderCard(byte[] avatar, String nickname, String userId, long times) {
        if (times < 0) throw BotException.invalid("Invalid usage count: " + times);
        String dataUri = avatar == null || avatar.length == 0 ? "" : ImageData.imageDataUri(avatar);
        String id = userId == null ? "" : userId;
        boolean hasNickname = nickname != null && !nickname.isBlank();
        String name = hasNickname ? nickname : id;
        String suffix = hasNickname && !id.isBlank() ? " (" + id + ")" : "";
        int maxNameWidth = (int) Math.max(0, 270 - SvgText.width(suffix, 16));
        String user = SvgText.escape(SvgText.fit(name, maxNameWidth, 16))
                + SvgText.escape(suffix);
        return renderer.template("usage.jte", Map.of(
                "avatar", dataUri,
                "user", user,
                "times", String.format(Locale.ROOT, "%07d", times)
        ));
    }

    // ════ Template ════════════════

    private UserInfo userInfo(CmdContext ctx, String userId) {
        try {
            return ctx.client().getUserInfo(userId);
        } catch (RuntimeException e) {
            log.warn("Usage user info failed: user={}", userId, e);
            return null;
        }
    }

    private byte[] avatar(UserInfo info) {
        if (info.avatar() == null || info.avatar().isBlank()) return null;
        try {
            HttpService.Response response = http.get(info.avatar(),
                    HttpService.Options.defaults().withMaxBytes(MAX_AVATAR_BYTES));
            if (!response.ok()) return null;
            byte[] bytes = response.body();
            String mime = MimeUtils.mime(bytes);
            if (mime == null || !mime.startsWith("image/")) return null;
            return bytes;
        } catch (RuntimeException e) {
            log.warn("Usage avatar failed: user={}", info.userId(), e);
            return null;
        }
    }

    // ════ Cmd ═════════════════════

    @Override
    public String getHelp(Language language) {
        return language == Language.EN ? """
                Usage
                Renders your all-time command usage card.
                Usage: Usage
                Aliases: 用量
                Access: >=0(normal)""" : """
                Usage
                渲染当前用户的历史指令用量卡片。
                用法：Usage
                别名：用量
                权限：>=0(normal)""";
    }
}
