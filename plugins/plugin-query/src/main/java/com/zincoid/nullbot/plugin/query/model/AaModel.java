package com.zincoid.nullbot.plugin.query.model;

import java.time.LocalDate;

/**
 * 归一化后的 AA 模型数据。
 * <p>Normalized AA model data.</p>
 *
 * @param name         the model name
 * @param creator      the model creator
 * @param releaseDate  the release date, nullable
 * @param intelligence the intelligence index, nullable
 * @param coding       the coding index, nullable
 * @param costPerTask  the cost per intelligence index task, nullable
 * @param inputPrice   the input price per 1M tokens, nullable
 * @param outputPrice  the output price per 1M tokens, nullable
 * @param outputSpeed  the median number of output tokens per second, nullable
 */
public record AaModel(
        String name,
        String creator,
        LocalDate releaseDate,
        Double intelligence,
        Double coding,
        Double costPerTask,
        Double inputPrice,
        Double outputPrice,
        Double outputSpeed
) {

    /**
     * 返回性价比比值：智能指数 / 单任务成本。
     * <p>Returns the value ratio: intelligence index divided by cost per task.</p>
     *
     * @return the ratio, or null when either value is missing or cost is not positive
     */
    public Double valueRatio() {
        if (intelligence == null || costPerTask == null || costPerTask <= 0) {
            return null;
        }
        return intelligence / costPerTask;
    }
}
