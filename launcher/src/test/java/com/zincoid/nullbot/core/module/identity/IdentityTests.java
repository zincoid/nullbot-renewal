package com.zincoid.nullbot.core.module.identity;

import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class IdentityTests {

    @Test
    void groupAndPrivateChatsKeepDistinctKeysForTheSamePlatformId() {
        String group = ChatIds.ofGroup("bot:42");
        String user = ChatIds.ofPrivate("bot:42");

        assertThat(group).isEqualTo("g:bot:42");
        assertThat(user).isEqualTo("p:bot:42");
        assertThat(ChatIds.type(group)).isEqualTo(ChatType.GROUP);
        assertThat(ChatIds.type(user)).isEqualTo(ChatType.PRIVATE);
        assertThat(ChatIds.rawId(group)).isEqualTo("bot:42");
        assertThat(ChatIds.rawId(user)).isEqualTo("bot:42");
        assertThat(ChatIds.type("bot:42")).isNull();
        assertThat(ChatIds.rawId("bot:42")).isNull();
    }

    @Test
    void userLabelsKeepTheIdWhenTheDisplayNameIsMissing() {
        assertThat(UserLabels.of("小明", "42")).isEqualTo("小明(42)");
        assertThat(UserLabels.of(" ", "42")).isEqualTo("42(42)");
        assertThat(UserLabels.of(null, "42")).isEqualTo("42(42)");
    }
}
