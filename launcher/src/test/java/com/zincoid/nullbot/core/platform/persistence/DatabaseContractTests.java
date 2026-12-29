package com.zincoid.nullbot.core.platform.persistence;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.GroupView;
import com.zincoid.nullbot.api.model.UserView;
import com.zincoid.nullbot.api.service.GroupOperations;
import com.zincoid.nullbot.api.service.UserOperations;
import com.zincoid.nullbot.api.util.JsonUtils;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.mapper.AiUsageMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.CmdUsageMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupKeywordMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.MessageMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.QuoteMapper;
import com.zincoid.nullbot.core.platform.persistence.po.AiUsage;
import com.zincoid.nullbot.core.platform.persistence.po.CmdUsage;
import com.zincoid.nullbot.core.platform.persistence.po.GroupKeyword;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import com.zincoid.nullbot.core.platform.persistence.po.Quote;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.Executors;
import java.util.stream.Collectors;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 核对两个数据库的实际表结构和 Mapper 读写行为。
 * <p>Checks the installed schema and mapper behavior on SQLite and MySQL.</p>
 */
@SpringBootTest
@ActiveProfiles("test")
class DatabaseContractTests {

    @Autowired
    private JdbcTemplate database;

    @Test
    void installedSchemaMatchesTheSharedBaseline(
            @Autowired DbProperties db, @Autowired DataSource dataSource) throws SQLException {
        // SQLite 启动时已建表。MySQL 脚本会切换数据库，只在准备独立实例时执行两遍。
        try (var connection = dataSource.getConnection()) {
            if (db.getType() == DbProperties.DbType.SQLITE) {
                ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema/schema-sqlite.sql"));
            }
            try (var keys = connection.getMetaData().getPrimaryKeys(connection.getCatalog(), null, "config")) {
                assertThat(keys.next()).isTrue();
                assertThat(keys.getString("COLUMN_NAME")).isEqualTo("key");
                assertThat(keys.next()).isFalse();
            }
        }
        String sql = switch (db.getType()) {
            case SQLITE -> """
                    SELECT t.name, c.name,
                           CASE WHEN c.type LIKE 'VARCHAR(%)' THEN CAST(substr(c.type, 9) AS INTEGER) END
                    FROM sqlite_schema t JOIN pragma_table_info(t.name) c
                    WHERE t.type = 'table' AND t.name NOT GLOB 'sqlite_*'
                    """;
            case MYSQL -> """
                    SELECT TABLE_NAME, COLUMN_NAME,
                           CASE WHEN DATA_TYPE = 'varchar' THEN CHARACTER_MAXIMUM_LENGTH END
                    FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
                    """;
        };
        var columns = database.query(sql,
                (row, _) -> new Column(row.getString(1), row.getString(2), row.getInt(3)));
        assertThat(columns).hasSize(101).extracting(Column::table).containsOnly(
                "config", "user_identity", "user_setting", "group_identity", "group_setting", "group_keyword",
                "cmd_disable", "file", "message", "memory", "attachment", "quote", "cmd_usage", "ai_usage");
        assertThat(columns).filteredOn(column -> column.table().equals("config"))
                .extracting(Column::name).containsExactlyInAnyOrder("key", "value", "updated_at");

        var widths = columns.stream()
                .filter(column -> column.length() > 0)
                .collect(Collectors.groupingBy(Column::length,
                        Collectors.mapping(column -> column.table() + "." + column.name(), Collectors.toList())));
        assertThat(widths).containsOnlyKeys(64, 128, 255, 256, 1000);
        assertThat(widths.get(64)).containsExactlyInAnyOrder(
                "user_identity.id", "user_setting.user_id", "group_identity.id", "group_setting.group_id",
                "group_keyword.group_id", "cmd_disable.chat_id", "cmd_disable.user_id", "file.user_id",
                "message.id", "message.chat_id", "message.user_id", "memory.chat_id",
                "attachment.message_id", "attachment.user_id",
                "quote.user_id", "cmd_usage.target_id", "cmd_usage.user_id", "ai_usage.target_id", "ai_usage.user_id");
        assertThat(widths.get(128)).containsExactlyInAnyOrder(
                "config.key", "group_keyword.cmd", "cmd_disable.cmd", "cmd_usage.cmd");
        assertThat(widths.get(255)).containsExactlyInAnyOrder(
                "group_keyword.keyword", "file.original", "file.stored", "file.description", "message.nickname",
                "attachment.original", "attachment.stored", "quote.nickname");
        assertThat(widths.get(256)).containsExactlyInAnyOrder("user_identity.name", "group_identity.name");
        assertThat(widths.get(1000)).containsExactly("quote.text");
    }

    @Test
    @Transactional
    void identityDefaultsMatchRegistration(@Autowired UserOperations users, @Autowired GroupOperations groups) {
        database.update("INSERT INTO user_identity (id, name) VALUES ('001', 'User')");
        database.update("INSERT INTO group_identity (id, name) VALUES ('001', 'Room')");
        assertThat(users.find("001")).isEqualTo(new UserView("001", "User", Access.NORMAL, false, false));
        assertThat(groups.find("001")).isEqualTo(new GroupView("001", "Room", Access.NORMAL, false, false));
    }

    @Test
    void keywordRoundTripsAtDeclaredLengthsAndRollsBack(
            @Autowired GroupKeywordMapper keywords, @Autowired TransactionTemplate transactions) {
        var rule = GroupKeyword.builder()
                .groupId("g".repeat(64))
                .keyword("词".repeat(255))
                .cmd("c".repeat(128))
                .args(List.of("你好", "a\"b", "{userId}"))
                .enabled(false)
                .build();
        transactions.executeWithoutResult(status -> {
            status.setRollbackOnly();
            assertThat(keywords.insert(rule)).isOne();
            assertThat(rule.getId()).isPositive();
            assertThat(keywords.selectById(rule.getId())).isEqualTo(rule);
            var args = database.queryForObject("SELECT args, enabled FROM group_keyword WHERE id = ?",
                    (row, _) -> {
                        assertThat(row.getInt("enabled")).isZero();
                        return JsonUtils.parse(row.getString("args"), String[].class);
                    }, rule.getId());
            assertThat(args).containsExactlyElementsOf(rule.getArgs());
        });
        assertThat(keywords.selectById(rule.getId())).isNull();
    }

    @Test
    @Transactional
    void quotesKeepOneThousandUnicodeCharacters(@Autowired QuoteMapper quotes) {
        var quote = Quote.builder()
                .time(LocalDateTime.of(2026, 1, 2, 12, 0))
                .userId("quote-author")
                .nickname("Author")
                .text("𠮷".repeat(1000))
                .build();
        quotes.insert(quote);
        assertThat(quotes.selectById(quote.getId())).isEqualTo(quote);
    }

    @Test
    @Transactional
    void messagesKeepMillisecondsAndSortByCreationTime(@Autowired MessageMapper messages) {
        String chat = "g:time-contract";
        LocalDateTime first = LocalDateTime.parse("2026-01-02T12:00:00.123");
        LocalDateTime second = LocalDateTime.parse("2026-01-02T12:00:00.124");
        var message = Message.builder()
                .chatId(chat)
                .userId("sender")
                .nickname("Sender")
                .role(MessageRole.USER)
                .content("hello");
        // 让插入顺序和 ID 顺序都与时间相反。
        messages.insert(message.id("time-a").createdAt(second).build());
        messages.insert(message.id("time-b").createdAt(first).build());

        var rows = messages.selectList(Wrappers.lambdaQuery(Message.class)
                .eq(Message::getChatId, chat)
                .orderByAsc(Message::getCreatedAt));
        assertThat(rows).extracting(Message::getCreatedAt).containsExactly(first, second);
        assertThat(messages.chats()).filteredOn(row -> chat.equals(row.getChatId()))
                .singleElement().satisfies(row -> assertThat(row.getLastAt()).isEqualTo(second));
    }

    @Test
    @Transactional
    void usageMappersSelectVendorSqlAndAccumulateByDate(
            @Autowired SqlSessionFactory sessions, @Autowired CmdUsageMapper commands, @Autowired AiUsageMapper ai) {
        var configuration = sessions.getConfiguration();
        for (var mapper : List.of(CmdUsageMapper.class, AiUsageMapper.class)) {
            var increase = configuration.getMappedStatement(mapper.getName() + ".increase");
            assertThat(increase.getDatabaseId()).isNotNull().isEqualTo(configuration.getDatabaseId());
        }
        LocalDate date = LocalDate.of(2026, 1, 2);
        String user = "usage-contract";
        commands.increase(date, ChatType.GROUP, "g", user, "Echo");
        commands.increase(date, ChatType.GROUP, "g", user, "Echo");
        commands.increase(date.plusDays(1), ChatType.GROUP, "g", user, "Echo");
        var daily = commands.selectList(Wrappers.lambdaQuery(CmdUsage.class)
                .eq(CmdUsage::getUserId, user)
                .orderByAsc(CmdUsage::getTime));
        assertThat(daily).extracting(CmdUsage::getTime).containsExactly(date, date.plusDays(1));
        assertThat(daily).extracting(CmdUsage::getCount).containsExactly(2L, 1L);
        assertThat(commands.totalByUser(user)).isEqualTo(3);
        assertThat(commands.summary(date, date).getTotal()).isEqualTo(2);

        ai.increase(date, ChatType.GROUP, "g", user, AiSource.GROUP_CHAT, 12, null);
        ai.increase(date, ChatType.GROUP, "g", user, AiSource.GROUP_CHAT, 8, 5);
        var usage = ai.selectOne(Wrappers.lambdaQuery(AiUsage.class).eq(AiUsage::getUserId, user));
        assertThat(usage.getTime()).isEqualTo(date);
        assertThat(usage.getCount()).isEqualTo(2L);
        assertThat(usage.getInputTokens()).isEqualTo(20L);
        assertThat(usage.getOutputTokens()).isEqualTo(5L);
        ai.increase(date.plusDays(1), ChatType.GROUP, "g", user, AiSource.GROUP_CHAT, 2, null);
        assertThat(ai.daily(date, date.plusDays(1))).extracting(row -> row.getCount()).containsExactly(2L, 1L);
    }

    @Test
    @Transactional
    void usageRowsGetGeneratedIdsAndStartAtOne(
            @Autowired CmdUsageMapper commands, @Autowired AiUsageMapper ai) {
        LocalDate day = LocalDate.of(2026, 1, 2);
        var command = CmdUsage.builder().time(day).chatType(ChatType.GROUP)
                .targetId("g").userId("u").cmd("Echo").build();
        var chat = AiUsage.builder().time(day).chatType(ChatType.GROUP)
                .targetId("g").userId("u").source(AiSource.GROUP_CHAT).build();
        commands.insert(command);
        ai.insert(chat);

        assertThat(command.getId()).isPositive();
        assertThat(chat.getId()).isPositive();
        assertThat(commands.selectById(command.getId()).getCount()).isOne();
        var stored = ai.selectById(chat.getId());
        assertThat(stored.getCount()).isOne();
        assertThat(stored.getInputTokens()).isZero();
        assertThat(stored.getOutputTokens()).isZero();
    }

    @Test
    void concurrentUsageIncrementsKeepOneRowPerKey(
            @Autowired CmdUsageMapper commands, @Autowired AiUsageMapper ai) throws Exception {
        LocalDate day = LocalDate.of(2026, 1, 2);
        String user = "usage-concurrency";
        Callable<Void> writer = () -> {
            for (int i = 0; i < 250; i++) {
                commands.increase(day, ChatType.GROUP, user, user, "Echo");
                ai.increase(day, ChatType.GROUP, user, user, AiSource.GROUP_CHAT, 2, 3);
            }
            return null;
        };
        try (var pool = Executors.newFixedThreadPool(4)) {
            for (var result : pool.invokeAll(List.of(writer, writer, writer, writer))) result.get();
            commands.increase(day, ChatType.PRIVATE, user, user, "Echo");
            ai.increase(day, ChatType.GROUP, user, user, AiSource.GROUP_POKE, null, 5);

            var calls = commands.selectList(Wrappers.lambdaQuery(CmdUsage.class).eq(CmdUsage::getUserId, user));
            assertThat(calls).extracting(CmdUsage::getCount).containsExactlyInAnyOrder(1000L, 1L);
            assertThat(commands.totalByUser(user)).isEqualTo(1001);
            var chats = ai.selectList(Wrappers.lambdaQuery(AiUsage.class).eq(AiUsage::getUserId, user));
            assertThat(chats).extracting(AiUsage::getCount).containsExactlyInAnyOrder(1000L, 1L);
            var summary = ai.summary(day, day);
            assertThat(summary.getTotal()).isEqualTo(1001);
            assertThat(summary.getInputTokens()).isEqualTo(2000);
            assertThat(summary.getOutputTokens()).isEqualTo(3005);
        } finally {
            database.update("DELETE FROM cmd_usage WHERE user_id = ?", user);
            database.update("DELETE FROM ai_usage WHERE user_id = ?", user);
        }
    }

    private record Column(String table, String name, int length) {
    }
}
