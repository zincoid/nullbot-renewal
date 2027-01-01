package com.zincoid.nullbot.api.model;

/**
 * 群设置快照，提交更新时仅写入非空字段。
 * <p>Immutable group settings. Only non-null fields are written on update.</p>
 *
 * @param groupId                 the platform group id
 * @param language                the reply language
 * @param joinNoticeEnabled       whether join notices are enabled
 * @param leaveNoticeEnabled      whether leave notices are enabled
 * @param antiRecallEnabled       whether anti-recall is enabled
 * @param limitEnabled            whether rate limiting is enabled
 * @param limitScope              the rate limit scope
 * @param limitCapacity           the rate limit capacity, which must be positive
 * @param limitRefill             the rate limit refill amount, which must be positive
 * @param limitInterval           the refill interval in minutes, from 1 to {@link #MAX_LIMIT_INTERVAL_MINUTES}
 * @param aiPrompt                the custom prompt, or an empty string to clear it
 * @param aiEffort                the AI reasoning effort
 * @param aiAutoChatEnabled       whether AI replies to ordinary group messages automatically
 * @param aiChatFrequency         the auto-chat probability per message, 0..1
 * @param aiInjectionGuardEnabled whether prompt injection protection is enabled
 * @param aiEpisodicMemoryEnabled whether episodic memory is enabled
 * @param aiSemanticMemoryEnabled whether semantic memory is enabled
 */
public record GroupSettings(
        String groupId,
        Language language,
        Boolean joinNoticeEnabled,
        Boolean leaveNoticeEnabled,
        Boolean antiRecallEnabled,
        Boolean limitEnabled,
        LimitScope limitScope,
        Integer limitCapacity,
        Integer limitRefill,
        Integer limitInterval,
        String aiPrompt,
        Effort aiEffort,
        Boolean aiAutoChatEnabled,
        Double aiChatFrequency,
        Boolean aiInjectionGuardEnabled,
        Boolean aiEpisodicMemoryEnabled,
        Boolean aiSemanticMemoryEnabled
) {

    /**
     * 限流器用纳秒计时，间隔换算后必须能用 long 表示。
     * <p>Largest whole-minute interval that fits in a signed 64-bit nanosecond count.</p>
     */
    public static final int MAX_LIMIT_INTERVAL_MINUTES = (int) (Long.MAX_VALUE / 60_000_000_000L);

    /**
     * 创建仅包含群 ID 的构建器，按需指定要修改的字段。
     * <p>Starts a partial update with just the group id.</p>
     *
     * @param groupId the platform group id
     * @return a new settings builder
     */
    public static Builder builder(String groupId) {
        return new Builder(groupId);
    }

    /**
     * 按名称填写群设置，未指定的字段保持为 null。
     * <p>Collects named group settings, leaving unspecified fields null.</p>
     */
    public static final class Builder {

        private final String groupId;
        private Language language;
        private Boolean joinNoticeEnabled;
        private Boolean leaveNoticeEnabled;
        private Boolean antiRecallEnabled;
        private Boolean limitEnabled;
        private LimitScope limitScope;
        private Integer limitCapacity;
        private Integer limitRefill;
        private Integer limitInterval;
        private String aiPrompt;
        private Effort aiEffort;
        private Boolean aiAutoChatEnabled;
        private Double aiChatFrequency;
        private Boolean aiInjectionGuardEnabled;
        private Boolean aiEpisodicMemoryEnabled;
        private Boolean aiSemanticMemoryEnabled;

        private Builder(String groupId) {
            this.groupId = groupId;
        }

        public Builder language(Language language) {
            this.language = language;
            return this;
        }

        public Builder joinNoticeEnabled(Boolean joinNoticeEnabled) {
            this.joinNoticeEnabled = joinNoticeEnabled;
            return this;
        }

        public Builder leaveNoticeEnabled(Boolean leaveNoticeEnabled) {
            this.leaveNoticeEnabled = leaveNoticeEnabled;
            return this;
        }

        public Builder antiRecallEnabled(Boolean antiRecallEnabled) {
            this.antiRecallEnabled = antiRecallEnabled;
            return this;
        }

        public Builder limitEnabled(Boolean limitEnabled) {
            this.limitEnabled = limitEnabled;
            return this;
        }

        public Builder limitScope(LimitScope limitScope) {
            this.limitScope = limitScope;
            return this;
        }

        public Builder limitCapacity(Integer limitCapacity) {
            this.limitCapacity = limitCapacity;
            return this;
        }

        public Builder limitRefill(Integer limitRefill) {
            this.limitRefill = limitRefill;
            return this;
        }

        public Builder limitInterval(Integer limitInterval) {
            this.limitInterval = limitInterval;
            return this;
        }

        public Builder aiPrompt(String aiPrompt) {
            this.aiPrompt = aiPrompt;
            return this;
        }

        public Builder aiEffort(Effort aiEffort) {
            this.aiEffort = aiEffort;
            return this;
        }

        public Builder aiAutoChatEnabled(Boolean aiAutoChatEnabled) {
            this.aiAutoChatEnabled = aiAutoChatEnabled;
            return this;
        }

        public Builder aiChatFrequency(Double aiChatFrequency) {
            this.aiChatFrequency = aiChatFrequency;
            return this;
        }

        public Builder aiInjectionGuardEnabled(Boolean aiInjectionGuardEnabled) {
            this.aiInjectionGuardEnabled = aiInjectionGuardEnabled;
            return this;
        }

        public Builder aiEpisodicMemoryEnabled(Boolean aiEpisodicMemoryEnabled) {
            this.aiEpisodicMemoryEnabled = aiEpisodicMemoryEnabled;
            return this;
        }

        public Builder aiSemanticMemoryEnabled(Boolean aiSemanticMemoryEnabled) {
            this.aiSemanticMemoryEnabled = aiSemanticMemoryEnabled;
            return this;
        }

        /**
         * 生成部分更新，未指定的字段仍为 null。
         * <p>Builds a partial update with unspecified fields left null.</p>
         *
         * @return the settings update
         */
        public GroupSettings build() {
            return new GroupSettings(
                    groupId, language, joinNoticeEnabled, leaveNoticeEnabled, antiRecallEnabled,
                    limitEnabled, limitScope, limitCapacity, limitRefill, limitInterval,
                    aiPrompt, aiEffort, aiAutoChatEnabled, aiChatFrequency,
                    aiInjectionGuardEnabled, aiEpisodicMemoryEnabled, aiSemanticMemoryEnabled);
        }
    }
}
