package com.zincoid.nullbot.core.platform.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zincoid.nullbot.core.platform.persistence.po.UserSetting;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface UserSettingMapper extends BaseMapper<UserSetting> {

    @Insert(databaseId = "mysql", value = """
            INSERT INTO user_setting (user_id) VALUES (#{userId})
            ON DUPLICATE KEY UPDATE user_id = user_id
            """)
    @Insert(databaseId = "sqlite", value = """
            INSERT INTO user_setting (user_id) VALUES (#{userId})
            ON CONFLICT(user_id) DO NOTHING
            """)
    void insertIfAbsent(String userId);
}
