package com.zincoid.nullbot.core.platform.persistence;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zaxxer.hikari.HikariDataSource;
import com.zincoid.nullbot.api.exception.BotException;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.api.model.GroupSettings;
import com.zincoid.nullbot.api.model.GroupView;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.model.LimitScope;
import com.zincoid.nullbot.api.model.UserSettings;
import com.zincoid.nullbot.api.model.UserView;
import com.zincoid.nullbot.api.service.GroupOperations;
import com.zincoid.nullbot.api.service.GroupSettingOperations;
import com.zincoid.nullbot.api.service.QuoteOperations;
import com.zincoid.nullbot.api.service.UserOperations;
import com.zincoid.nullbot.api.service.UserSettingOperations;
import com.zincoid.nullbot.api.util.JsonUtils;
import com.zincoid.nullbot.core.module.rule.CmdDisableService;
import com.zincoid.nullbot.core.module.rule.GroupKeywordService;
import com.zincoid.nullbot.core.platform.persistence.enums.AiSource;
import com.zincoid.nullbot.core.platform.persistence.enums.ChatType;
import com.zincoid.nullbot.core.platform.persistence.enums.MessageRole;
import com.zincoid.nullbot.core.platform.persistence.mapper.AiUsageMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.AttachmentMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.CmdUsageMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupKeywordMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.MessageMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.QuoteMapper;
import com.zincoid.nullbot.core.platform.persistence.po.AiUsage;
import com.zincoid.nullbot.core.platform.persistence.po.Attachment;
import com.zincoid.nullbot.core.platform.persistence.po.CmdUsage;
import com.zincoid.nullbot.core.platform.persistence.po.GroupKeyword;
import com.zincoid.nullbot.core.platform.persistence.po.Message;
import com.zincoid.nullbot.core.platform.persistence.po.Quote;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ScriptUtils;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.sql.SQLException;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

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
    void installedKeysAndDefaultsMatchTheSharedSchema(
            @Autowired DbProperties db, @Autowired DataSource dataSource) throws SQLException {
        // SQLite 启动时已建表。MySQL 脚本会切换数据库，只在准备独立实例时执行两遍。
        if (db.getType() == DbProperties.DbType.SQLITE) {
            try (var connection = dataSource.getConnection()) {
                ScriptUtils.executeSqlScript(connection, new ClassPathResource("schema/schema-sqlite.sql"));
            }
        }
        var columns = installedColumns(db);
        assertThat(columns).hasSize(106);
        assertThat(columns).filteredOn(Column::primary).extracting(Column::path).containsExactlyInAnyOrder(
                "config.key", "user_identity.id", "user_setting.user_id", "group_identity.id", "group_setting.group_id",
                "group_keyword.id", "cmd_disable.id", "file.id", "message.id", "attachment.id", "quote.id",
                "episodic_memory.id", "semantic_memory.id", "cmd_usage.id", "ai_usage.id");
        assertThat(columns).filteredOn(Column::nullable).extracting(Column::path).containsExactlyInAnyOrder(
                "config.value", "user_setting.private_ai_prompt", "group_setting.ai_prompt", "cmd_disable.expires_at",
                "file.user_id", "file.description", "message.reasoning");
        String timestamp = db.getType() == DbProperties.DbType.MYSQL ? "datetime(3)" : "datetime";
        assertThat(columns).filteredOn(column -> column.name().endsWith("_at")).hasSize(10)
                .allSatisfy(column -> {
                    assertThat(column.type()).as(column.path()).isEqualTo(timestamp);
                    assertThat(column.defaultValue()).as(column.path()).isNull();
                });
        var required = Set.of("message.role", "attachment.size", "file.type", "file.size");
        assertThat(columns).filteredOn(column -> required.contains(column.path())).hasSize(4)
                .extracting(Column::defaultValue).containsOnlyNulls();
    }

    @Test
    void columnOrderMatchesTheSharedSchema(@Autowired DbProperties db) {
        var columns = installedColumns(db);
        assertThat(columns).filteredOn(column -> column.table().equals("config"))
                .extracting(Column::name).containsExactly("key", "value", "updated_at");
        assertThat(columns).filteredOn(column -> column.table().equals("user_identity"))
                .extracting(Column::name)
                .containsExactly("id", "name", "access", "private_cmd_enabled", "private_ai_chat_enabled");
        assertThat(columns).filteredOn(column -> column.table().equals("user_setting"))
                .extracting(Column::name).containsExactly(
                        "user_id", "private_ai_prompt", "private_ai_effort", "private_ai_injection_guard_enabled",
                        "private_ai_episodic_memory_enabled", "private_ai_semantic_memory_enabled");
        assertThat(columns).filteredOn(column -> column.table().equals("group_identity"))
                .extracting(Column::name).containsExactly("id", "name", "access", "cmd_enabled", "ai_chat_enabled");
        assertThat(columns).filteredOn(column -> column.table().equals("group_setting"))
                .extracting(Column::name).containsExactly(
                        "group_id", "language", "join_notice_enabled", "leave_notice_enabled", "anti_recall_enabled",
                        "limit_enabled", "limit_scope", "limit_capacity", "limit_refill", "limit_interval",
                        "ai_prompt", "ai_effort", "ai_injection_guard_enabled", "ai_episodic_memory_enabled",
                        "ai_semantic_memory_enabled", "ai_auto_chat_enabled", "ai_auto_chat_frequency");
        assertThat(columns).filteredOn(column -> column.table().equals("group_keyword"))
                .extracting(Column::name).containsExactly("id", "group_id", "keyword", "cmd", "args", "enabled");
        assertThat(columns).filteredOn(column -> column.table().equals("cmd_disable"))
                .extracting(Column::name)
                .containsExactly("id", "chat_type", "target_id", "user_id", "cmd", "expires_at");
        assertThat(columns).filteredOn(column -> column.table().equals("file"))
                .extracting(Column::name).containsExactly(
                        "id", "user_id", "original", "stored", "description", "size", "type", "created_at");
        assertThat(columns).filteredOn(column -> column.table().equals("message"))
                .extracting(Column::name).containsExactly(
                        "id", "chat_type", "target_id", "external_id", "sender_id", "sender_name",
                        "role", "status", "content", "reasoning", "created_at");
        assertThat(columns).filteredOn(column -> column.table().equals("attachment"))
                .extracting(Column::name)
                .containsExactly("id", "message_id", "original", "stored", "size", "created_at");
        assertThat(columns).filteredOn(column -> column.table().equals("quote"))
                .extracting(Column::name).containsExactly("id", "author_id", "author_name", "text", "created_at");
        for (String table : List.of("episodic_memory", "semantic_memory")) {
            assertThat(columns).filteredOn(column -> column.table().equals(table))
                    .extracting(Column::name)
                    .containsExactly("id", "chat_type", "target_id", "content", "created_at", "updated_at");
        }
        assertThat(columns).filteredOn(column -> column.table().equals("cmd_usage"))
                .extracting(Column::name)
                .containsExactly("id", "time", "chat_type", "target_id", "user_id", "cmd", "count");
        assertThat(columns).filteredOn(column -> column.table().equals("ai_usage"))
                .extracting(Column::name).containsExactly(
                        "id", "time", "chat_type", "target_id", "user_id", "source",
                        "count", "input_tokens", "output_tokens");
    }

    @Test
    void varcharLengthsMatchInputLimits(@Autowired DbProperties db) {
        var widths = installedColumns(db).stream()
                .filter(column -> column.length() > 0)
                .collect(Collectors.groupingBy(Column::length, Collectors.mapping(Column::path, Collectors.toList())));
        assertThat(widths).containsOnlyKeys(64, 128, 256);
        assertThat(widths.get(64)).containsExactlyInAnyOrder(
                "user_identity.id", "user_setting.user_id", "group_identity.id", "group_setting.group_id",
                "group_keyword.group_id", "cmd_disable.target_id", "cmd_disable.user_id", "file.user_id",
                "message.target_id", "message.external_id", "message.sender_id",
                "episodic_memory.target_id", "semantic_memory.target_id",
                "quote.author_id", "cmd_usage.target_id", "cmd_usage.user_id",
                "ai_usage.target_id", "ai_usage.user_id");
        assertThat(widths.get(128)).containsExactlyInAnyOrder(
                "config.key", "group_keyword.keyword", "group_keyword.cmd", "cmd_disable.cmd", "cmd_usage.cmd");
        assertThat(widths.get(256)).containsExactlyInAnyOrder(
                "user_identity.name", "group_identity.name", "message.sender_name",
                "file.original", "file.stored", "file.description",
                "attachment.original", "attachment.stored", "quote.author_name");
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
    @Transactional
    void settingKeysAreUniquePerTableAndDefaultsMatchTheServices(
            @Autowired UserSettingOperations users, @Autowired GroupSettingOperations groups) {
        String id = "setting-owner";
        String userInsert = "INSERT INTO user_setting (user_id) VALUES (?)";
        String groupInsert = "INSERT INTO group_setting (group_id) VALUES (?)";
        database.update(userInsert, id);
        database.update(groupInsert, id);

        assertThat(users.get(id)).isEqualTo(new UserSettings(id, null, Effort.HIGH, true, false, false));
        assertThat(groups.get(id)).isEqualTo(GroupSettings.builder(id)
                .language(Language.AUTO)
                .joinNoticeEnabled(false)
                .leaveNoticeEnabled(false)
                .antiRecallEnabled(false)
                .limitEnabled(true)
                .limitScope(LimitScope.USER)
                .limitCapacity(5)
                .limitRefill(2)
                .limitInterval(1)
                .aiEffort(Effort.HIGH)
                .aiInjectionGuardEnabled(true)
                .aiEpisodicMemoryEnabled(false)
                .aiSemanticMemoryEnabled(false)
                .aiAutoChatEnabled(false)
                .aiChatFrequency(0.001)
                .build());
        for (String insert : List.of(userInsert, groupInsert)) {
            assertThatThrownBy(() -> database.update(insert, id))
                    .isInstanceOf(DataAccessException.class)
                    .hasRootCauseInstanceOf(SQLException.class);
        }
    }

    @Test
    void keywordRoundTripsAtDeclaredLengthsAndRollsBack(
            @Autowired GroupKeywordMapper keywords, @Autowired TransactionTemplate transactions) {
        var rule = GroupKeyword.builder()
                .groupId("g".repeat(64))
                .keyword("词".repeat(128))
                .cmd("c".repeat(128))
                .args(List.of("你好", "a\"b", "{userId}", "--room={groupId}"))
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
    void keywordArgumentsAreAlwaysStoredAsArrays(@Autowired GroupKeywordService keywords) {
        String sql = "SELECT args FROM group_keyword WHERE id = ?";
        var rule = keywords.add("room", "hi", "Echo", null);
        Long id = rule.getId();
        assertThat(rule.getArgs()).isEmpty();
        assertThat(database.queryForObject(sql, String.class, id)).isEqualTo("[]");

        var args = List.of("你好", "a\"b", "{userId}", "{groupId}");
        keywords.update("room", id, "hi", "回响", args);
        keywords.setEnabled("room", id, false);
        assertThat(keywords.listAll("room").getFirst().getArgs()).containsExactlyElementsOf(args);
        keywords.update("room", id, "hi", "Echo", List.of());
        assertThat(database.queryForObject(sql, String.class, id)).isEqualTo("[]");
        keywords.update("room", id, "hi", "Echo", args);
        keywords.update("room", id, "hi", "Echo", null);
        assertThat(database.queryForObject(sql, String.class, id)).isEqualTo("[]");
        assertThatThrownBy(() -> database.update("UPDATE group_keyword SET args = NULL WHERE id = ?", id))
                .isInstanceOf(DataAccessException.class);
    }

    @Test
    @Transactional
    void keywordUniquenessFollowsTheDatabaseCollation(
            @Autowired DbProperties db, @Autowired GroupKeywordService keywords) {
        var first = keywords.add("room", "Hi", "Echo", null);
        if (db.getType() == DbProperties.DbType.SQLITE) {
            var second = keywords.add("room", "hi", "Echo", null);
            assertThat(keywords.listAll("room")).containsExactly(first, second);
        } else {
            assertThatThrownBy(() -> keywords.add("room", "hi", "Echo", null))
                    .isInstanceOfSatisfying(BotException.class,
                            error -> assertThat(error.kind()).isEqualTo(BotException.Kind.CONFLICT));
            assertThat(keywords.listAll("room")).containsExactly(first);
        }
    }

    @Test
    void concurrentKeywordCreatesLeaveOneRuleAndOneConflict(@Autowired GroupKeywordService keywords)
            throws Exception {
        String group = "keyword-concurrency";
        var start = new CyclicBarrier(2);
        Callable<Boolean> create = () -> {
            start.await(5, TimeUnit.SECONDS);
            try {
                keywords.add(group, "hi", "Echo", null);
                return true;
            } catch (BotException error) {
                assertThat(error.kind()).isEqualTo(BotException.Kind.CONFLICT);
                assertThat(error.getCause()).isInstanceOf(DataAccessException.class);
                return false;
            }
        };
        try (var pool = Executors.newFixedThreadPool(2)) {
            var first = pool.submit(create);
            var second = pool.submit(create);
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder(true, false);
            assertThat(keywords.listAll(group)).hasSize(1);
        } finally {
            database.update("DELETE FROM group_keyword WHERE group_id = ?", group);
        }
    }

    @Test
    @Transactional
    void disableRulesStoreTheTargetAndEnforceTheFullKey(@Autowired CmdDisableService rules) {
        rules.addGroup("001", "*", "Echo", null);
        rules.addGroup("001", "001", "Echo", null);
        rules.addPrivate("001", "Echo", null);
        var users = database.queryForList("""
                SELECT user_id FROM cmd_disable WHERE target_id = '001' AND cmd = 'Echo'
                ORDER BY chat_type, id
                """, String.class);
        assertThat(users).containsExactly("*", "001", "001");
        assertThatThrownBy(() -> database.update("""
                INSERT INTO cmd_disable (chat_type, target_id, user_id, cmd)
                VALUES (0, '001', '*', 'Echo')
                """)).isInstanceOf(DataAccessException.class);
    }

    @Test
    void concurrentDisableWritesKeepOnePermanentRule(
            @Autowired CmdDisableService rules, @Autowired DbProperties db,
            @Autowired TransactionTemplate transactions) throws Exception {
        String group = "disable-concurrency";
        var start = new CyclicBarrier(2);
        try (var pool = Executors.newFixedThreadPool(2)) {
            var temporary = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return rules.addGroup(group, "*", "Echo", Duration.ofMinutes(5));
            });
            var permanent = pool.submit(() -> {
                start.await(5, TimeUnit.SECONDS);
                return rules.addGroup(group, "*", "Echo", null);
            });
            var stored = permanent.get(10, TimeUnit.SECONDS);
            assertThat(temporary.get(10, TimeUnit.SECONDS).getId()).isEqualTo(stored.getId());
            assertThat(stored.getExpiresAt()).isNull();
            assertThat(rules.listGroup(group)).containsExactly(stored);

            if (db.getType() == DbProperties.DbType.MYSQL) {
                // 可重复读事务先取得缺行快照，再尝试修改另一事务刚提交的永久规则。
                transactions.executeWithoutResult(_ -> {
                    assertThat(rules.findGroup(group, "member", "Echo")).isNull();
                    var member = CompletableFuture.supplyAsync(
                            () -> rules.addGroup(group, "member", "Echo", null), pool)
                            .orTimeout(10, TimeUnit.SECONDS).join();
                    assertThat(rules.addGroup(group, "member", "Echo", Duration.ofMinutes(1)))
                            .isEqualTo(member);
                });
            }
        } finally {
            database.update("DELETE FROM cmd_disable WHERE chat_type = 0 AND target_id = ?", group);
        }
    }

    @Test
    @Transactional
    void identicalQuotesInOneMillisecondHaveStablePages(
            @Autowired QuoteMapper mapper, @Autowired QuoteOperations quotes) {
        var time = LocalDateTime.of(2026, 1, 2, 12, 0, 0, 123_000_000);
        var quote = Quote.builder().authorId("0012").authorName("").text("same").createdAt(time);
        var first = quote.build();
        var second = quote.build();
        mapper.insert(first);
        mapper.insert(second);
        assertThat(mapper.selectById(first.getId())).isEqualTo(first);
        assertThat(quotes.page("0012", 1, 1).items().getFirst().id()).isEqualTo(second.getId());
        assertThat(quotes.page("0012", 2, 1).items().getFirst().id()).isEqualTo(first.getId());
    }

    @Test
    void attachmentForeignKeysAreEnabledOnNewConnections(
            @Autowired DbProperties db, @Autowired DataSource dataSource) throws SQLException {
        if (db.getType() == DbProperties.DbType.MYSQL) {
            assertThat(database.queryForObject("SELECT @@foreign_key_checks", Integer.class)).isOne();
            return;
        }
        assertThat(database.queryForObject("PRAGMA foreign_keys", Integer.class)).isOne();
        dataSource.unwrap(HikariDataSource.class).getHikariPoolMXBean().softEvictConnections();
        assertThat(database.queryForObject("PRAGMA foreign_keys", Integer.class)).isOne();
        assertThat(database.queryForList("PRAGMA foreign_key_check")).isEmpty();
    }

    @Test
    @Transactional
    void messageTimeAndAttachmentOwnershipRoundTrip(
            @Autowired MessageMapper messages, @Autowired AttachmentMapper attachments) {
        String target = "time-contract";
        LocalDateTime first = LocalDateTime.parse("2026-01-02T12:00:00.123");
        LocalDateTime second = LocalDateTime.parse("2026-01-02T12:00:00.124");
        var message = Message.builder()
                .chatType(ChatType.GROUP)
                .targetId(target)
                .senderId("sender")
                .senderName("Sender")
                .role(MessageRole.USER)
                .content("hello");
        var later = message.externalId("9").createdAt(second).build();
        messages.insert(later);
        messages.insert(message.externalId("10").createdAt(first).build());

        var rows = messages.selectList(Wrappers.lambdaQuery(Message.class)
                .eq(Message::getChatType, ChatType.GROUP)
                .eq(Message::getTargetId, target)
                .orderByAsc(Message::getCreatedAt));
        assertThat(rows).extracting(Message::getCreatedAt).containsExactly(first, second);
        assertThat(messages.chats()).filteredOn(row -> target.equals(row.getTargetId()))
                .singleElement().satisfies(row -> assertThat(row.getLastAt()).isEqualTo(second));

        var file = Attachment.builder().original("image").stored("image.bin").size(0L).createdAt(first);
        assertThatThrownBy(() -> attachments.insert(file.messageId(-1L).build()))
                .isInstanceOf(DataAccessException.class);
        var attachment = file.messageId(later.getId()).build();
        attachments.insert(attachment);
        assertThat(attachments.selectById(attachment.getId())).isEqualTo(attachment);
        attachments.insert(file.messageId(later.getId()).stored("other.bin").build());
        assertThat(attachments.selectCount(Wrappers.lambdaQuery(Attachment.class)
                .eq(Attachment::getMessageId, later.getId()))).isEqualTo(2L);
        assertThatThrownBy(() -> messages.deleteById(later.getId())).isInstanceOf(DataAccessException.class);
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
        var start = new CyclicBarrier(4);
        Callable<Void> writer = () -> {
            start.await(5, TimeUnit.SECONDS);
            commands.increase(day, ChatType.GROUP, user, user, "Echo");
            start.await(5, TimeUnit.SECONDS);
            ai.increase(day, ChatType.GROUP, user, user, AiSource.GROUP_CHAT, 2, 3);
            return null;
        };
        try (var pool = Executors.newFixedThreadPool(4)) {
            for (var result : pool.invokeAll(List.of(writer, writer, writer, writer))) result.get();
            commands.increase(day, ChatType.PRIVATE, user, user, "Echo");
            ai.increase(day, ChatType.GROUP, user, user, AiSource.GROUP_POKE, null, 5);

            var calls = commands.selectList(Wrappers.lambdaQuery(CmdUsage.class).eq(CmdUsage::getUserId, user));
            assertThat(calls).extracting(CmdUsage::getCount).containsExactlyInAnyOrder(4L, 1L);
            assertThat(commands.totalByUser(user)).isEqualTo(5);
            var chats = ai.selectList(Wrappers.lambdaQuery(AiUsage.class).eq(AiUsage::getUserId, user));
            assertThat(chats).extracting(AiUsage::getCount).containsExactlyInAnyOrder(4L, 1L);
            var summary = ai.summary(day, day);
            assertThat(summary.getTotal()).isEqualTo(5);
            assertThat(summary.getInputTokens()).isEqualTo(8);
            assertThat(summary.getOutputTokens()).isEqualTo(17);
        } finally {
            database.update("DELETE FROM cmd_usage WHERE user_id = ?", user);
            database.update("DELETE FROM ai_usage WHERE user_id = ?", user);
        }
    }

    private List<Column> installedColumns(DbProperties db) {
        String sql = switch (db.getType()) {
            case SQLITE -> """
                    SELECT t.name, c.name, c.pk, c."notnull" = 0, c.dflt_value, lower(c.type),
                           CASE WHEN c.type LIKE 'VARCHAR(%)' THEN CAST(substr(c.type, 9) AS INTEGER) END
                    FROM sqlite_schema t JOIN pragma_table_info(t.name) c
                    WHERE t.type = 'table' AND t.name NOT GLOB 'sqlite_*'
                    ORDER BY t.name, c.cid
                    """;
            case MYSQL -> """
                    SELECT TABLE_NAME, COLUMN_NAME, COLUMN_KEY = 'PRI', IS_NULLABLE = 'YES', COLUMN_DEFAULT,
                           COLUMN_TYPE, CASE WHEN DATA_TYPE = 'varchar' THEN CHARACTER_MAXIMUM_LENGTH END
                    FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = DATABASE()
                    ORDER BY TABLE_NAME, ORDINAL_POSITION
                    """;
        };
        return database.query(sql, (row, _) -> new Column(
                row.getString(1), row.getString(2), row.getBoolean(3), row.getBoolean(4),
                row.getString(5), row.getString(6), row.getInt(7)));
    }

    private record Column(
            String table, String name, boolean primary, boolean nullable, String defaultValue, String type, int length
    ) {
        String path() {
            return table + "." + name;
        }
    }
}
