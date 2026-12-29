package com.zincoid.nullbot.core.platform.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zincoid.nullbot.core.platform.persistence.po.GroupSetting;
import org.apache.ibatis.annotations.Insert;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface GroupSettingMapper extends BaseMapper<GroupSetting> {

    @Insert(databaseId = "mysql", value = """
            INSERT INTO group_setting (group_id) VALUES (#{groupId})
            ON DUPLICATE KEY UPDATE group_id = group_id
            """)
    @Insert(databaseId = "sqlite", value = """
            INSERT INTO group_setting (group_id) VALUES (#{groupId})
            ON CONFLICT(group_id) DO NOTHING
            """)
    void insertIfAbsent(String groupId);
}
