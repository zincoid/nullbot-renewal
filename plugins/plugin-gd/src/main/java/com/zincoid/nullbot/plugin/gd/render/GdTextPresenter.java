package com.zincoid.nullbot.plugin.gd.render;

import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.plugin.gd.model.B20View;
import com.zincoid.nullbot.plugin.gd.model.LevelView;
import com.zincoid.nullbot.plugin.gd.model.SearchView;
import com.zincoid.nullbot.plugin.gd.service.GdScore;
import com.zincoid.nullbot.spi.model.MsgContent;

/**
 * 以文字展示查询结果，关卡详情可附带缩略图。
 * <p>Formats text results with an optional thumbnail for level details.</p>
 */
public final class GdTextPresenter implements GdPresenter {

    @Override
    public MsgContent search(Language language, SearchView view) {
        StringBuilder body = new StringBuilder();
        body.append(GdText.SEARCH_TITLE.of(language, view.query(), view.page())).append('\n');
        for (int i = 0; i < view.levels().size(); i++) {
            SearchView.LevelSummary level = view.levels().get(i);
            body.append(i + 1).append(". ").append(level.name())
                    .append(" (").append(level.id()).append(") · ")
                    .append(level.difficulty()).append(" · ")
                    .append(level.author()).append(" · ⭐")
                    .append(level.stars()).append('\n');
        }
        body.append(GdText.SEARCH_PROMPT.of(language, view.waitSeconds()));
        return MsgContent.of(body.toString());
    }

    @Override
    public MsgContent level(Language language, LevelView view) {
        MsgContent.Builder builder = MsgContent.builder().text(levelText(language, view));
        if (view.thumbnail() != null) {
            builder.imageBase64(view.thumbnail());
        }
        return builder.build();
    }

    @Override
    public MsgContent b20(Language language, B20View view) {
        StringBuilder body = new StringBuilder();
        String label = GdFormat.b20Label(view, language);
        if (view.local()) {
            body.append(label).append(": ");
        }
        body.append(view.userName()).append(" #").append(view.userId()).append('\n');
        body.append(GdText.COMPLETED.of(language)).append(" ")
                .append(view.beatenTotal()).append(" · ")
                .append(GdText.IN_PROGRESS.of(language)).append(" ")
                .append(view.beatingTotal()).append('\n');
        body.append(label).append(": ")
                .append(GdFormat.score(view.score())).append('\n');
        body.append(GdText.HIGHEST_TIER.of(language)).append(": ")
                .append(view.highestTier()).append(" · ")
                .append(GdText.SAMPLE.of(language)).append(": ")
                .append(view.sample());
        if (view.sample() < GdScore.B20_SIZE) {
            body.append(" (").append(GdText.FEWER_THAN_20.of(language)).append(")");
        }
        if (view.unratedTotal() > 0) {
            body.append(" · ").append(GdText.UNRATED_SKIPPED.of(language, view.unratedTotal()));
        }
        body.append('\n');
        int limit = view.top().size();
        if (limit > 0) {
            body.append(GdText.TOP_N.of(language, limit)).append(":\n");
            for (int i = 0; i < limit; i++) {
                B20View.Play play = view.top().get(i);
                body.append(i + 1).append(". ").append(play.name())
                        .append(" (").append(play.levelId()).append(") — ")
                        .append(GdText.TIER.of(language)).append(" ")
                        .append(GdText.TIER_VALUE.of(language, play.tier(), play.rating()))
                        .append(" · ").append(play.progress())
                        .append("% · rt ").append(GdFormat.score(play.rt())).append('\n');
            }
        }
        body.append(GdFormat.b20Note(view, language));
        return MsgContent.of(body.toString());
    }

    private static String levelText(Language language, LevelView view) {
        StringBuilder body = new StringBuilder();
        body.append(view.name()).append(" (").append(view.id()).append(")\n");
        body.append(GdText.AUTHOR.of(language)).append(": ")
                .append(view.author()).append(" · ")
                .append(GdText.DIFFICULTY.of(language)).append(": ")
                .append(view.difficulty()).append(" · ⭐")
                .append(view.stars()).append('\n');
        body.append(GdText.DOWNLOADS.of(language)).append(": ")
                .append(GdFormat.number(view.downloads())).append(" · ")
                .append(GdText.LIKES.of(language)).append(": ")
                .append(GdFormat.number(view.likes())).append('\n');
        body.append(GdText.LENGTH.of(language)).append(": ")
                .append(view.length()).append(" · ")
                .append(GdText.OBJECTS.of(language)).append(": ")
                .append(GdFormat.objectCount(view.objects())).append('\n');
        if (view.tier() != null) {
            body.append("GDDL: ").append(GdText.TIER.of(language)).append(" ")
                    .append(view.tier())
                    .append(" · ").append(GdText.RATING.of(language)).append(" ")
                    .append(GdFormat.decimal(view.rating()))
                    .append(" · ").append(GdText.ENJOYMENT.of(language)).append(" ")
                    .append(GdFormat.decimal(view.enjoyment()));
            if (view.ratingCount() != null) {
                body.append(" · ").append(GdFormat.number(view.ratingCount())).append(" ")
                        .append(GdText.RATINGS.of(language));
            }
            if (view.aredlPosition() != null) {
                body.append(" · AREDL #").append(view.aredlPosition());
            }
            body.append('\n');
        } else {
            body.append("GDDL: ").append(view.gddlFailed()
                    ? GdText.GDDL_QUERY_FAILED.of(language)
                    : GdText.GDDL_NOT_RATED.of(language)).append('\n');
        }
        if (view.song() != null && !view.song().isBlank()) {
            body.append(GdText.SONG.of(language)).append(": ").append(view.song());
            if (view.songId() != null) {
                body.append(" · ID ").append(view.songId());
            }
            body.append('\n');
        }
        String description = GdFormat.description(view.description(), 200);
        if (!description.isEmpty()) {
            body.append(GdText.DESCRIPTION.of(language)).append(": ").append(description);
        }
        return body.toString().stripTrailing();
    }
}
