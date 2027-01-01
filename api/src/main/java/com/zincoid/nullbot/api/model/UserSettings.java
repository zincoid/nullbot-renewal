package com.zincoid.nullbot.api.model;

/**
 * 用户设置快照，提交更新时仅写入非空字段。
 * <p>Immutable user settings. Only non-null fields are written on update.</p>
 *
 * @param userId                         the platform user id
 * @param privateAiPrompt                the custom prompt, or an empty string to clear it
 * @param privateAiEffort                the AI reasoning effort
 * @param privateAiInjectionGuardEnabled whether prompt injection protection is enabled
 * @param privateAiEpisodicMemoryEnabled whether episodic memory is enabled
 * @param privateAiSemanticMemoryEnabled whether semantic memory is enabled
 */
public record UserSettings(
        String userId,
        String privateAiPrompt,
        Effort privateAiEffort,
        Boolean privateAiInjectionGuardEnabled,
        Boolean privateAiEpisodicMemoryEnabled,
        Boolean privateAiSemanticMemoryEnabled
) {

    /**
     * 创建仅包含用户 ID 的构建器，按需指定要修改的字段。
     * <p>Starts a partial update with just the user id.</p>
     *
     * @param userId the platform user id
     * @return a new settings builder
     */
    public static Builder builder(String userId) {
        return new Builder(userId);
    }

    /**
     * 按名称填写用户设置，未指定的字段保持为 null。
     * <p>Collects named user settings, leaving unspecified fields null.</p>
     */
    public static final class Builder {

        private final String userId;
        private String privateAiPrompt;
        private Effort privateAiEffort;
        private Boolean privateAiInjectionGuardEnabled;
        private Boolean privateAiEpisodicMemoryEnabled;
        private Boolean privateAiSemanticMemoryEnabled;

        private Builder(String userId) {
            this.userId = userId;
        }

        public Builder privateAiPrompt(String privateAiPrompt) {
            this.privateAiPrompt = privateAiPrompt;
            return this;
        }

        public Builder privateAiEffort(Effort privateAiEffort) {
            this.privateAiEffort = privateAiEffort;
            return this;
        }

        public Builder privateAiInjectionGuardEnabled(Boolean privateAiInjectionGuardEnabled) {
            this.privateAiInjectionGuardEnabled = privateAiInjectionGuardEnabled;
            return this;
        }

        public Builder privateAiEpisodicMemoryEnabled(Boolean privateAiEpisodicMemoryEnabled) {
            this.privateAiEpisodicMemoryEnabled = privateAiEpisodicMemoryEnabled;
            return this;
        }

        public Builder privateAiSemanticMemoryEnabled(Boolean privateAiSemanticMemoryEnabled) {
            this.privateAiSemanticMemoryEnabled = privateAiSemanticMemoryEnabled;
            return this;
        }

        /**
         * 生成部分更新，未指定的字段仍为 null。
         * <p>Builds a partial update with unspecified fields left null.</p>
         *
         * @return the settings update
         */
        public UserSettings build() {
            return new UserSettings(
                    userId, privateAiPrompt, privateAiEffort, privateAiInjectionGuardEnabled,
                    privateAiEpisodicMemoryEnabled, privateAiSemanticMemoryEnabled);
        }
    }
}
