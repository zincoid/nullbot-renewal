package com.zincoid.nullbot.core.platform.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zincoid.nullbot.core.platform.persistence.po.User;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserMapper extends BaseMapper<User> {

    @Insert(databaseId = "mysql", value = """
            INSERT INTO user_identity (id, name, access) VALUES (#{id}, #{name}, #{access})
            ON DUPLICATE KEY UPDATE name = #{name}
            """)
    @Insert(databaseId = "sqlite", value = """
            INSERT INTO user_identity (id, name, access) VALUES (#{id}, #{name}, #{access})
            ON CONFLICT(id) DO UPDATE SET name = excluded.name
            """)
    void register(User user);
}
