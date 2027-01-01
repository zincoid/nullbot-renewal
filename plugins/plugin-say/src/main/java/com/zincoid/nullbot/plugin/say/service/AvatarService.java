package com.zincoid.nullbot.plugin.say.service;

import com.zincoid.nullbot.api.http.HttpService;
import com.zincoid.nullbot.api.render.ImageData;
import com.zincoid.nullbot.spi.model.UserInfo;
import com.zincoid.nullbot.spi.port.BotClient;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;

/**
 * 获取语录作者的头像，下载失败时仍可渲染纯文字卡片。
 * <p>Loads the quote author’s avatar, falling back to a text-only card on failure.</p>
 */
@Slf4j
@RequiredArgsConstructor
public final class AvatarService {

    private static final HttpService.Options OPTIONS = HttpService.Options.defaults()
            .withMaxBytes(5 * 1024 * 1024);

    private final HttpService http;

    /**
     * 查询作者并下载头像，供卡片模板内联显示。
     * <p>Resolves the author and downloads an avatar to embed in the card.</p>
     *
     * @param client the bot client for the current event
     * @param userId the quote author's id
     * @return the image data URI, or an empty string if unavailable
     */
    public String dataUri(BotClient client, String userId) {
        if (userId == null || userId.isBlank()) return "";
        try {
            UserInfo info = client.getUserInfo(userId);
            if (info == null || info.avatar() == null || info.avatar().isBlank()) {
                return "";
            }
            HttpService.Response response = http.get(info.avatar(), OPTIONS);
            if (!response.ok()) return "";
            return ImageData.imageDataUri(response.body());
        } catch (RuntimeException e) {
            log.warn("Say avatar failed: author={}", userId, e);
            return "";
        }
    }
}
