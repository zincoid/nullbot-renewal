package com.zincoid.nullbot.plugin.sb6657.service;

import com.zincoid.nullbot.core.module.http.HttpService;
import com.zincoid.nullbot.core.platform.exception.BotException;
import com.zincoid.nullbot.core.platform.util.JsonUtils;
import lombok.RequiredArgsConstructor;

import java.time.Duration;

/**
 * 从 SB6657 获取随机烂梗并校验响应。
 * <p>Fetches random memes from SB6657 and validates the response.</p>
 */
@RequiredArgsConstructor
public final class SB6657Service {

    private static final String API_URL = "https://api.hguofichp.cn/machine/getRandOne";
    private static final HttpService.Options OPTIONS = HttpService.Options.defaults()
            .withConnectTimeout(Duration.ofSeconds(10))
            .withRequestTimeout(Duration.ofSeconds(15))
            .withMaxBytes(1024 * 1024)
            .withHeader("Accept", "application/json");

    private final HttpService http;

    /**
     * 获取一条随机烂梗。
     * <p>Fetches one random meme.</p>
     *
     * @return a meme with non-blank text
     * @throws SB6657Exception if the request fails or the response is invalid
     */
    public Meme random() {
        HttpService.Response response;
        try {
            response = http.get(API_URL, OPTIONS);
        } catch (BotException e) {
            throw new SB6657Exception("Request failed", e);
        }
        if (response.status() != 200)
            throw new SB6657Exception("HTTP " + response.status());

        MachineResp resp;
        try {
            resp = JsonUtils.parse(response.text(), MachineResp.class);
        } catch (BotException e) {
            throw new SB6657Exception("Invalid response", e);
        }
        if (resp == null || resp.code() == null || resp.code() != 200
                || resp.data() == null || resp.data().barrage() == null
                || resp.data().barrage().isBlank())
            throw new SB6657Exception("Invalid response: " + resp);
        return resp.data();
    }

    // ════ Records ═════════════════

    /**
     * 可直接发送的烂梗。
     * <p>A meme ready to send.</p>
     *
     * @param id      the optional meme identifier
     * @param barrage the text to send
     */
    public record Meme(Long id, String barrage) {
    }

    private record MachineResp(Integer code, Meme data) {
    }
}
