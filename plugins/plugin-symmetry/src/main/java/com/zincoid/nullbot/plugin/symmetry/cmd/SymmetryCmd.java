package com.zincoid.nullbot.plugin.symmetry.cmd;

import com.zincoid.nullbot.core.bot.cmd.Cmd;
import com.zincoid.nullbot.core.bot.cmd.CmdArgs;
import com.zincoid.nullbot.core.bot.cmd.CmdContext;
import com.zincoid.nullbot.core.bot.cmd.CmdMapping;
import com.zincoid.nullbot.core.platform.persistence.enums.Language;
import com.zincoid.nullbot.plugin.symmetry.service.SymmetryException;
import com.zincoid.nullbot.plugin.symmetry.service.SymmetryService;
import com.zincoid.nullbot.plugin.symmetry.service.SymmetryService.Mode;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import com.zincoid.nullbot.spi.model.MsgDetail;
import com.zincoid.nullbot.spi.model.MsgSegment;
import com.zincoid.nullbot.spi.model.UserInfo;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 对称指令：把图片的一半镜像到另一侧。
 * <p>Symmetry command: mirrors one half of an image onto the other side.</p>
 */
@Slf4j
@CmdMapping({"Symmetry", "图像对称", "对称"})
@RequiredArgsConstructor
public class SymmetryCmd implements Cmd {

    private final SymmetryService images;

    // ════ Run ═════════════════════

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        MsgContent content = event.content();
        Mode mode = Mode.LEFT;
        if (args.hasNext()) {
            Mode parsed = parseMode(args.peek());
            if (parsed != null) {
                mode = parsed;
                args.next();
            }
        }
        String replyId = content.replyId();
        List<String> sources = new ArrayList<>();
        if (replyId != null) sources.addAll(replyImages(ctx, replyId));
        for (MsgSegment segment : content.segments()) {
            if (segment instanceof MsgSegment.Image image
                    && image.url() != null && !image.url().isBlank())
                sources.add(image.url());
        }
        if (args.hasNext()) {
            long userId = args.nextLong();
            sources.add(avatar(ctx, Long.toString(userId)));
        } else {
            for (String userId : content.atIds()) {
                if (userId != null && !userId.isBlank())
                    sources.add(avatar(ctx, userId));
            }
        }
        if (sources.isEmpty()) {
            throw ctx.warn(replyId != null
                    ? SymmetryText.NO_IMAGE_IN_REPLY
                    : SymmetryText.MISSING_SOURCE);
        }
        int sent = 0;
        for (String source : sources) {
            try {
                ctx.send(MsgContent.builder()
                        .imageBase64(images.render(source, mode))
                        .build());
                sent++;
            } catch (SymmetryException e) {
                log.warn("Symmetry image failed: {}", e.getMessage());
            }
        }
        if (sent == 0)
            throw ctx.warn(SymmetryText.IMAGE_FAILED);
        log.info("Symmetry sent: mode={}, images={}", mode, sent);
    }

    // ════ Helpers ═════════════════

    private static List<String> replyImages(CmdContext ctx, String replyId) {
        MsgDetail detail;
        try {
            detail = ctx.client().getMsg(replyId);
        } catch (RuntimeException e) {
            log.warn("Cannot read replied message: {}", replyId, e);
            throw ctx.warn(SymmetryText.READ_FAILED);
        }
        return detail.content().segments().stream()
                .filter(MsgSegment.Image.class::isInstance)
                .map(MsgSegment.Image.class::cast)
                .map(MsgSegment.Image::url)
                .filter(url -> url != null && !url.isBlank())
                .toList();
    }

    private static String avatar(CmdContext ctx, String userId) {
        UserInfo info;
        try {
            info = ctx.client().getUserInfo(userId);
        } catch (RuntimeException e) {
            log.warn("Cannot fetch avatar: {}", userId, e);
            throw ctx.warn(SymmetryText.AVATAR_FAILED);
        }
        if (info == null || info.avatar() == null || info.avatar().isBlank())
            throw ctx.warn(SymmetryText.NO_AVATAR);
        return info.avatar();
    }

    private static Mode parseMode(String value) {
        if (value == null) return null;
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "左", "left" -> Mode.LEFT;
            case "右", "right" -> Mode.RIGHT;
            case "上", "top" -> Mode.TOP;
            case "下", "bottom" -> Mode.BOTTOM;
            default -> null;
        };
    }

    // ════ Cmd ═════════════════════

    @Override
    public String getHelp(Language language) {
        return language == Language.EN ? """
                Symmetry
                Mirrors one half of an image onto the other side.
                Usage:
                1. [reply image] Symmetry [mode]
                2. Symmetry [mode] [attached image]
                3. Symmetry [mode] <QQ id | @user>
                Mode: left/right/top/bottom (default left)
                Aliases: 图像对称/对称
                Access: >=0(normal)""" : """
                Symmetry
                将图片的一半镜像到另一侧。
                用法：
                1. [引用图片] Symmetry [方式]
                2. Symmetry [方式] [附加图片]
                3. Symmetry [方式] <QQ号 | @用户>
                方式：左/右/上/下（默认左）
                别名：图像对称/对称
                权限：>=0(normal)""";
    }
}
