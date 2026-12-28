package com.zincoid.nullbot.core.platform.persistence;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * 绑定 {@code bot.db} 下的数据库参数，默认使用 SQLite。
 * <p>Binds {@code bot.db} settings and selects SQLite by default.</p>
 */
@Getter
@Setter
@ConfigurationProperties("bot.db")
public class DbProperties {

    private DbType type = DbType.SQLITE;
    private Mysql mysql = new Mysql();
    private Sqlite sqlite = new Sqlite();

    public enum DbType {
        MYSQL,
        SQLITE
    }

    /**
     * MySQL 连接参数。
     * <p>MySQL connection parameters.</p>
     */
    @Getter
    @Setter
    public static class Mysql {

        private String host = "localhost";
        private int port = 3306;
        private String database = "";
        private String username = "";
        private String password = "";
    }

    /**
     * SQLite 连接参数。
     * <p>SQLite connection parameters.</p>
     */
    @Getter
    @Setter
    public static class Sqlite {

        /**
         * 启动时自动创建缺失的 SQLite 目录和数据库文件。
         * <p>Missing directories and the database file are created at startup.</p>
         */
        private String path = "./data/sqlite.db";
    }
}
