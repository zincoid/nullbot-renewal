package com.zincoid.nullbot;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.zincoid.nullbot.core.bot.command.CmdProperties;
import com.zincoid.nullbot.core.bot.plugin.PluginProperties;
import com.zincoid.nullbot.core.platform.persistence.DbProperties;
import com.zincoid.nullbot.core.platform.persistence.PageUtils;
import com.zincoid.nullbot.core.platform.storage.FileProperties;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.nio.file.Path;
import java.sql.SQLException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;
import javax.sql.DataSource;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class NullBotApplicationTests {

    @Test
    void testProfileUsesIsolatedStorageAndPlugins(
            @Autowired FileProperties files, @Autowired PluginProperties plugins,
            @Autowired CmdProperties commands) {
        Path runtime = Path.of("target/test-runtime");
        assertThat(Path.of(files.getRoot()).normalize()).isEqualTo(runtime.resolve("files"));
        assertThat(Path.of(plugins.getDir()).normalize()).isEqualTo(runtime.resolve("plugins"));
        assertThat(plugins.isEnabled()).isTrue();
        assertThat(commands.isIgnoreCase()).isTrue();
    }

    @Test
    void selectedDatabaseMatchesJdbcAndMyBatis(
            @Value("${nullbot.db.type}") String requested, @Autowired DbProperties db,
            @Autowired DataSource dataSource, @Autowired SqlSessionFactory sessions,
            @Autowired PaginationInnerInterceptor pagination) throws SQLException {
        assertThat(db.getType().name()).isEqualToIgnoringCase(requested);
        try (var connection = dataSource.getConnection()) {
            var metadata = connection.getMetaData();
            assertThat(metadata.getDatabaseProductName()).isEqualToIgnoringCase(requested);
            if (db.getType() == DbProperties.DbType.SQLITE) {
                Path file = Path.of(db.getSqlite().getPath()).normalize();
                assertThat(file.getParent()).isEqualTo(Path.of("target/test-runtime/data"));
                String path = file.toAbsolutePath().toString().replace('\\', '/');
                assertThat(metadata.getURL()).startsWith("jdbc:sqlite:" + path + "?");
            } else {
                assertThat(connection.getCatalog()).isEqualTo("nullbot_renewal");
            }
        }
        assertThat(sessions.getConfiguration().getDatabaseId()).isEqualToIgnoringCase(requested);
        assertThat(pagination.getDbType()).isEqualTo(DbType.valueOf(db.getType().name()));
    }

    @Test
    void paginationUsesTheSameLimitAsServiceQueries(@Autowired PaginationInnerInterceptor pagination) {
        assertThat(pagination.getMaxLimit()).isEqualTo(100L);
        var page = PageUtils.of(0, 101);
        assertThat(page.getCurrent()).isOne();
        assertThat(page.getSize()).isEqualTo(pagination.getMaxLimit());
    }

    @Test
    void asyncRunnerExecutesOnVirtualThreads(
            @Autowired @Qualifier("AsyncRunner") ExecutorService executor) throws Exception {
        var task = executor.submit(() -> Thread.currentThread().isVirtual());
        assertThat(task.get(5, TimeUnit.SECONDS)).isTrue();
    }
}
