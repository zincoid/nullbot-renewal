package com.zincoid.nullbot.plugin.gd.render;

import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.plugin.gd.model.B20View;
import com.zincoid.nullbot.plugin.gd.model.LevelView;
import com.zincoid.nullbot.plugin.gd.model.SearchView;
import com.zincoid.nullbot.spi.model.MsgContent;

/**
 * 将 GD 视图呈现为图片或文本消息。
 * <p>Presents GD views as images or text messages.</p>
 */
public interface GdPresenter {

    /**
     * 呈现搜索结果列表。
     * <p>Presents the search result list.</p>
     *
     * @param language the reply language
     * @param view     the search view
     * @return the message content
     */
    MsgContent search(Language language, SearchView view);

    /**
     * 呈现关卡详情。
     * <p>Presents the level detail.</p>
     *
     * @param language the reply language
     * @param view     the level view
     * @return the message content
     */
    MsgContent level(Language language, LevelView view);

    /**
     * 呈现 GDDL 或本地 B20 排行。
     * <p>Presents a GDDL or local B20 ranking.</p>
     *
     * @param language the reply language
     * @param view     the ranking view
     * @return the message content
     */
    MsgContent b20(Language language, B20View view);
}
