package com.zincoid.nullbot.core.platform.configuration;

import com.baomidou.mybatisplus.annotation.DbType;
import com.baomidou.mybatisplus.autoconfigure.ConfigurationCustomizer;
import com.baomidou.mybatisplus.extension.plugins.inner.PaginationInnerInterceptor;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.model.LimitScope;
import com.zincoid.nullbot.core.platform.persistence.EnumValueTypeHandler;
import com.zincoid.nullbot.core.platform.util.PageUtils;
import org.apache.ibatis.mapping.DatabaseIdProvider;
import org.apache.ibatis.mapping.VendorDatabaseIdProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.util.Properties;

/**
 * 配置公共枚举映射、分页与数据库方言。
 * <p>Configures public enum mappings, pagination and database dialects.</p>
 */
@Configuration
public class MybatisPlusConfiguration {

    /**
     * 仅为公共枚举注册数值映射，内部枚举继续使用 MyBatis-Plus 的映射规则。
     * <p>Registers numeric mappings for public enums while retaining MyBatis-Plus defaults for internal enums.</p>
     *
     * @return the type handler customizer
     */
    @Bean
    public ConfigurationCustomizer publicEnumMappings() {
        return configuration -> {
            var registry = configuration.getTypeHandlerRegistry();
            registry.register(Access.class, new EnumValueTypeHandler<>(Access::getValue, Access::fromValue));
            registry.register(BizType.class, new EnumValueTypeHandler<>(BizType::getValue, BizType::fromValue));
            registry.register(Effort.class, new EnumValueTypeHandler<>(Effort::getValue, Effort::fromValue));
            registry.register(Language.class, new EnumValueTypeHandler<>(Language::getValue, Language::fromValue));
            registry.register(LimitScope.class,
                    new EnumValueTypeHandler<>(LimitScope::getValue, LimitScope::fromValue));
        };
    }

    /**
     * 注册分页拦截器，按数据库类型选择方言并限制单页最大条数。
     * <p>Registers the pagination interceptor, selects the dialect by database type, and caps the page size.</p>
     *
     * @param properties the database properties
     * @return the pagination inner interceptor
     */
    @Bean
    public PaginationInnerInterceptor paginationInnerInterceptor(DbProperties properties) {
        DbType dbType = properties.getType() == DbProperties.DbType.SQLITE ? DbType.SQLITE : DbType.MYSQL;
        PaginationInnerInterceptor interceptor = new PaginationInnerInterceptor(dbType);
        interceptor.setMaxLimit(PageUtils.MAX_SIZE);
        return interceptor;
    }

    /**
     * 注册数据库厂商标识，供 XML 中的 {@code databaseId} 选择方言 SQL。
     * <p>Registers the vendor database id used by XML {@code databaseId} statements.</p>
     *
     * @return the database id provider
     */
    @Bean
    public DatabaseIdProvider databaseIdProvider() {
        VendorDatabaseIdProvider provider = new VendorDatabaseIdProvider();
        Properties properties = new Properties();
        properties.setProperty("MySQL", "mysql");
        properties.setProperty("SQLite", "sqlite");
        provider.setProperties(properties);
        return provider;
    }
}
