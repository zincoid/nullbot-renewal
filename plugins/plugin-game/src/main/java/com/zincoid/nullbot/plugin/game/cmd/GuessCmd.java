package com.zincoid.nullbot.plugin.game.cmd;

import com.zincoid.nullbot.api.cmd.Cmd;
import com.zincoid.nullbot.api.cmd.CmdArgs;
import com.zincoid.nullbot.api.cmd.CmdContext;
import com.zincoid.nullbot.api.cmd.CmdMapping;
import com.zincoid.nullbot.api.input.InputMode;
import com.zincoid.nullbot.api.input.InputResult;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.service.ConfigOperations;
import com.zincoid.nullbot.plugin.game.service.GameResources;
import com.zincoid.nullbot.spi.event.GroupMsgEvent;
import com.zincoid.nullbot.spi.model.MsgContent;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;

/**
 * 按分类或角色随机抽取图片，截取局部供群成员抢答。
 * <p>Picks an image by category or character and shows the group a cropped clue.</p>
 */
@Slf4j
@CmdMapping({"Guess", "猜"})
@RequiredArgsConstructor
public class GuessCmd implements Cmd {

    private static final String PREFIX_KEY = "cmd_prefix";
    private static final int WAIT_TIMEOUT_SECONDS = 99;
    private static final int MAX_RETRIES = 10;
    private static final int MAX_CROP_ATTEMPTS = 100;
    private static final double CROP_RATIO = 0.1;
    private static final int CROP_PADDING = 250;
    private static final double TRANSPARENT_RATIO = 0.75;
    private static final List<String> ALIASES = List.of("Guess", "猜");

    private final ConfigOperations config;
    private final GameResources resources;
    private final Map<String, Guess> games = new ConcurrentHashMap<>();

    // ════ Command ═════════════════

    @Override
    public void run(CmdContext ctx, GroupMsgEvent event, CmdArgs args) {
        String groupId = event.groupId();
        String prefix = config.getString(PREFIX_KEY);
        if (args.hasOpt("forfeit", "f")) {
            if (!games.containsKey(groupId)) throw ctx.info(GameText.GUESS_NOT_PLAYING);
            ctx.cancelInput(InputMode.GS);
            log.info("Guess forfeited: group={}", groupId);
            return;
        }
        if (games.containsKey(groupId)) throw ctx.info(GameText.GUESS_ALREADY_PLAYING);

        Guess guess = create(ctx, args);
        if (games.putIfAbsent(groupId, guess) != null) throw ctx.info(GameText.GUESS_ALREADY_PLAYING);
        try {
            ctx.send(MsgContent.builder()
                    .text(ctx.text(GameText.GUESS_START))
                    .imageBase64(guess.cropped)
                    .text(ctx.text(GameText.GUESS_HINT, prefix, prefix, prefix))
                    .build());
            log.info("Guess started: group={}, answer={}", groupId, guess.answer);
            play(ctx, groupId, guess, prefix);
        } finally {
            games.remove(groupId);
        }
    }

    @Override
    public String getHelp(Language language) {
        String prefix = config.getString(PREFIX_KEY);
        return (language == Language.EN ? """
                Guess
                Plays a multiplayer image-guessing game.
                Usage: Guess [keyword]
                Options: -f/--forfeit  forfeit the game
                Notes: picks a random image by exact category or character name and sends a cropped part;\
                 answer with "%sanswer" or give up with "%s%s".
                Aliases: 猜
                Access: >=0(normal)""" : """
                Guess
                多人猜图。
                用法：Guess [关键词]
                选项：-f/--forfeit  放弃游戏
                说明：按分类或角色名精确随机抽取图片并发送裁剪图；回答格式为 %s答案，发送 %s%s 放弃。
                别名：猜
                权限：>=0(normal)""").formatted(prefix, prefix, prefix);
    }

    // ════ Game ════════════════════

    private void play(CmdContext ctx, String groupId, Guess guess, String prefix) {
        String forfeit = prefix + prefix;
        String pattern = inputPattern(prefix);
        while (guess.times < MAX_RETRIES) {
            guess.times++;
            List<InputResult> inputs = ctx.input(InputMode.GS, pattern, WAIT_TIMEOUT_SECONDS);
            if (inputs.isEmpty() || forfeit.equals(inputs.getFirst().message().trim())) {
                end(ctx, groupId, guess,
                        ctx.text(GameText.GUESS_END, guess.answer));
                return;
            }
            InputResult input = inputs.getFirst();
            String answer = input.message().substring(prefix.length()).trim();
            if (guess.answer.equals(answer)) {
                ctx.send(MsgContent.builder()
                        .text(ctx.text(GameText.GUESS_CORRECT,
                                nickname(ctx, input.userId()), guess.answer, guess.times))
                        .image(guess.resource.path().toUri().toString())
                        .build());
                log.info("Guess correct: group={}, user={}", groupId, input.userId());
                return;
            }
            ctx.send(MsgContent.builder()
                    .at(input.userId())
                    .text(ctx.text(GameText.GUESS_WRONG))
                    .build());
            log.info("Guess wrong: group={}, user={}", groupId, input.userId());
        }
        end(ctx, groupId, guess,
                ctx.text(GameText.GUESS_FAIL, MAX_RETRIES, guess.answer));
    }

    private void end(CmdContext ctx, String groupId, Guess guess, String text) {
        ctx.send(MsgContent.builder()
                .text(text)
                .image(guess.resource.path().toUri().toString())
                .build());
        log.info("Guess ended: group={}, answer={}", groupId, guess.answer);
    }

    private Guess create(CmdContext ctx, CmdArgs args) {
        String keyword = args.rest("").trim();
        GameResources.Resource resource = resources.random(keyword);
        if (resource == null) throw ctx.info(GameText.GUESS_NO_IMAGES);
        return new Guess(resource, resource.character(), crop(ctx, resource));
    }

    // ════ Image processing ════════

    private String crop(CmdContext ctx, GameResources.Resource resource) {
        BufferedImage image;
        try {
            image = ImageIO.read(resource.path().toFile());
        } catch (IOException | RuntimeException e) {
            throw ctx.warn(GameText.GUESS_CROP_FAILED);
        }
        if (image == null) throw ctx.warn(GameText.GUESS_CROP_FAILED);

        int width = image.getWidth();
        int height = image.getHeight();
        int padding = Math.min(CROP_PADDING, Math.min(width, height) / 4);
        int cropWidth = Math.clamp((int) (width * CROP_RATIO), 1, width - 2 * padding);
        int cropHeight = Math.clamp((int) (height * CROP_RATIO), 1, height - 2 * padding);
        int xMax = Math.max(padding, width - cropWidth - padding);
        int yMax = Math.max(padding, height - cropHeight - padding);

        if (!image.getColorModel().hasAlpha()) {
            return encode(ctx, image.getSubimage(
                    random(padding, xMax), random(padding, yMax), cropWidth, cropHeight));
        }

        for (int attempt = 0; attempt < MAX_CROP_ATTEMPTS; attempt++) {
            BufferedImage crop = image.getSubimage(
                    random(padding, xMax), random(padding, yMax), cropWidth, cropHeight);
            if (transparentRatio(crop) <= TRANSPARENT_RATIO) return encode(ctx, crop);
        }
        throw ctx.warn(GameText.GUESS_CROP_FAILED);
    }

    private static String encode(CmdContext ctx, BufferedImage image) {
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", out)) throw new IOException("No PNG writer");
            return Base64.getEncoder().encodeToString(out.toByteArray());
        } catch (IOException e) {
            throw ctx.warn(GameText.GUESS_CROP_FAILED);
        }
    }

    private static int random(int min, int max) {
        return max <= min ? min : ThreadLocalRandom.current().nextInt(min, max + 1);
    }

    private static double transparentRatio(BufferedImage image) {
        int width = image.getWidth();
        int height = image.getHeight();
        int[] pixels = image.getRGB(0, 0, width, height, null, 0, width);
        int transparent = 0;
        for (int pixel : pixels) {
            if (((pixel >>> 24) & 0xff) == 0) {
                transparent++;
            }
        }
        return (double) transparent / (width * height);
    }

    // ════ Answers ═════════════════

    private static String inputPattern(String prefix) {
        String quoted = Pattern.quote(prefix);
        String aliases = String.join("|", ALIASES.stream().map(Pattern::quote).toList());
        String cmd = quoted + "(?i:" + aliases + ")(?:\\s|$)";
        return "(?!" + cmd + ")" + quoted + ".+";
    }

    private static String nickname(CmdContext ctx, String userId) {
        try {
            return ctx.client().getUserInfo(userId).nickname();
        } catch (RuntimeException e) {
            return userId;
        }
    }

    private static final class Guess {

        private final GameResources.Resource resource;
        private final String answer;
        private final String cropped;
        private int times;

        private Guess(GameResources.Resource resource, String answer, String cropped) {
            this.resource = resource;
            this.answer = answer;
            this.cropped = cropped;
        }
    }
}
