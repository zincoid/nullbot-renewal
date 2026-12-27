package com.zincoid.nullbot.plugin.gd.model;

import java.util.List;

/**
 * GDDL 与本地 B20 共用的排行视图。展示行数不影响评分样本数。
 * <p>Shared ranking view. The displayed rows do not change the scoring sample.</p>
 *
 * @param local        whether the records come from local progress
 * @param userId       the GDDL or chat user id
 * @param userName     the display name
 * @param avatar       the optional avatar bytes
 * @param beatenTotal  the number of completed levels
 * @param beatingTotal the number of levels in progress
 * @param unratedTotal the number of local levels skipped for lack of ratings
 * @param score        the B20 score
 * @param highestTier  the highest tier in the B20
 * @param sample       the number of records averaged
 * @param top          the ranked rows to display
 */
public record B20View(
        boolean local,
        String userId,
        String userName,
        byte[] avatar,
        int beatenTotal,
        int beatingTotal,
        int unratedTotal,
        double score,
        int highestTier,
        int sample,
        List<Play> top
) {

    public record Play(long levelId, String name, int tier, double rating, int progress, double rt) {
    }
}
