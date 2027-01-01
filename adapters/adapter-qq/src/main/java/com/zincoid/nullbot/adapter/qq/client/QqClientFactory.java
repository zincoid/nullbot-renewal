package com.zincoid.nullbot.adapter.qq.client;

import com.zincoid.nullbot.adapter.qq.QqMessageIndex;
import com.zincoid.nullbot.adapter.qq.QqProperties;
import com.zincoid.nullbot.adapter.qq.QqTarget;
import com.zincoid.nullbot.adapter.qq.api.QqApi;
import com.zincoid.nullbot.adapter.qq.api.QqMedia;
import org.springframework.stereotype.Component;

/**
 * 为入站事件和账号生命周期创建 QQ 出站客户端。
 * <p>Creates {@link QqClient} instances with event or lifecycle context.</p>
 */
@Component
public class QqClientFactory {

    private final QqApi api;
    private final QqMessageIndex index;
    private final QqProperties properties;
    private final QqMedia media;

    /**
     * 创建客户端工厂。
     * <p>Creates the client factory.</p>
     *
     * @param api        the API client
     * @param index      the message index
     * @param properties the adapter properties
     * @param media      the media sender
     */
    public QqClientFactory(
            QqApi api, QqMessageIndex index, QqProperties properties,
            QqMedia media) {
        this.api = api;
        this.index = index;
        this.properties = properties;
        this.media = media;
    }

    /**
     * 创建出站客户端。
     * <p>Creates an outbound client.</p>
     *
     * @param selfId      the bot account id
     * @param eventTarget the inbound event target, nullable for the lifecycle client
     * @return the client
     */
    public QqClient create(String selfId, QqTarget eventTarget) {
        return new QqClient(api, index, properties, selfId, eventTarget, media);
    }
}
