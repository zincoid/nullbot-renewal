package com.zincoid.nullbot.core.platform.persistence;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.zincoid.nullbot.api.model.Access;
import com.zincoid.nullbot.api.model.BizType;
import com.zincoid.nullbot.api.model.Effort;
import com.zincoid.nullbot.api.model.Language;
import com.zincoid.nullbot.api.model.LimitScope;
import com.zincoid.nullbot.api.util.JsonUtils;
import com.zincoid.nullbot.core.platform.persistence.mapper.FileMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.GroupSettingMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.UserMapper;
import com.zincoid.nullbot.core.platform.persistence.mapper.UserSettingMapper;
import com.zincoid.nullbot.core.platform.persistence.po.File;
import com.zincoid.nullbot.core.platform.persistence.po.Group;
import com.zincoid.nullbot.core.platform.persistence.po.GroupSetting;
import com.zincoid.nullbot.core.platform.persistence.po.User;
import com.zincoid.nullbot.core.platform.persistence.po.UserSetting;
import org.apache.ibatis.session.SqlSessionFactory;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
@Transactional
class EnumMappingTests {

    @Autowired
    private JdbcTemplate database;
    @Autowired
    private JsonMapper json;

    @ParameterizedTest
    @CsvSource({"BANNED,-2", "RESTRICTED,-1", "NORMAL,0", "MANAGER,1", "ADMIN,2"})
    void accessMapsUsersAndGroups(
            Access access, int code, @Autowired UserMapper users, @Autowired GroupMapper groups) {
        assertJsonMapping(access, code);
        User user = new User("enum-user", "User");
        user.setAccess(access);
        users.insert(user);
        assertThat(database.queryForObject(
                "SELECT access FROM user_identity WHERE id = ?", Integer.class, user.getId()))
                .isEqualTo(code);
        assertThat(users.selectById(user.getId()).getAccess()).isEqualTo(access);

        Group group = new Group("enum-group", "Group");
        groups.insert(group);
        groups.update(Wrappers.<Group>lambdaUpdate()
                .eq(Group::getId, group.getId())
                .set(Group::getAccess, access));
        assertThat(database.queryForObject(
                "SELECT access FROM group_identity WHERE id = ?", Integer.class, group.getId()))
                .isEqualTo(code);
        assertThat(groups.selectById(group.getId()).getAccess()).isEqualTo(access);
    }

    @ParameterizedTest
    @CsvSource({"IMAGE,0", "VIDEO,1", "AUDIO,2", "MEME,3"})
    void fileTypeMapsInWritesAndPredicates(BizType type, int code, @Autowired FileMapper files) {
        assertJsonMapping(type, code);
        File file = File.builder().userId("enum-user").original("sample").stored("stored")
                .size(0L).type(type).createdAt(LocalDateTime.of(2026, 1, 2, 12, 0)).build();
        files.insert(file);
        assertThat(database.queryForObject("SELECT type FROM file WHERE id = ?", Integer.class, file.getId()))
                .isEqualTo(code);
        File found = files.selectOne(Wrappers.<File>lambdaQuery()
                .eq(File::getId, file.getId())
                .eq(File::getType, type));
        assertThat(found.getType()).isEqualTo(type);
    }

    @ParameterizedTest
    @CsvSource({"MINIMAL,0", "LOW,1", "MEDIUM,2", "HIGH,3", "XHIGH,4", "MAX,5", "ULTRA,6"})
    void effortMapsPrivateAndGroupSettings(
            Effort effort, int code, @Autowired UserSettingMapper users, @Autowired GroupSettingMapper groups) {
        assertJsonMapping(effort, code);
        UserSetting user = UserSetting.builder().userId("enum-user").privateAiEffort(effort).build();
        users.insert(user);
        assertThat(database.queryForObject(
                "SELECT private_ai_effort FROM user_setting WHERE user_id = ?", Integer.class, user.getUserId()))
                .isEqualTo(code);
        assertThat(users.selectById(user.getUserId()).getPrivateAiEffort()).isEqualTo(effort);

        GroupSetting group = GroupSetting.builder().groupId("enum-group").build();
        groups.insert(group);
        group.setAiEffort(effort);
        groups.updateById(group);
        assertThat(database.queryForObject(
                "SELECT ai_effort FROM group_setting WHERE group_id = ?", Integer.class, group.getGroupId()))
                .isEqualTo(code);
        assertThat(groups.selectById(group.getGroupId()).getAiEffort()).isEqualTo(effort);
    }

    @ParameterizedTest
    @CsvSource({"AUTO,0", "ZH,1", "EN,2"})
    void languageMapsGroupSettings(Language language, int code, @Autowired GroupSettingMapper groups) {
        assertJsonMapping(language, code);
        GroupSetting group = GroupSetting.builder().groupId("enum-group").language(language).build();
        groups.insert(group);
        assertThat(database.queryForObject(
                "SELECT language FROM group_setting WHERE group_id = ?", Integer.class, group.getGroupId()))
                .isEqualTo(code);
        assertThat(groups.selectById(group.getGroupId()).getLanguage()).isEqualTo(language);
    }

    @ParameterizedTest
    @CsvSource({"USER,0,user", "GROUP,1,group", "FUNC,2,func"})
    void limitScopeMapsGroupSettings(
            LimitScope scope, int code, String label, @Autowired GroupSettingMapper groups) {
        assertJsonMapping(scope, code);
        assertThat(scope.getLabel()).isEqualTo(label);
        assertThat(LimitScope.fromLabel(" " + scope.name() + " ")).isEqualTo(scope);
        GroupSetting group = GroupSetting.builder().groupId("enum-group").limitScope(scope).build();
        groups.insert(group);
        assertThat(database.queryForObject(
                "SELECT limit_scope FROM group_setting WHERE group_id = ?", Integer.class, group.getGroupId()))
                .isEqualTo(code);
        assertThat(groups.selectById(group.getGroupId()).getLimitScope()).isEqualTo(scope);
    }

    @Test
    void unknownAccessCodesDecodeToNull(@Autowired UserMapper users, @Autowired GroupMapper groups) {
        database.update("INSERT INTO user_identity (id, name, access) VALUES ('unknown', 'User', 99)");
        database.update("INSERT INTO group_identity (id, name, access) VALUES ('unknown', 'Group', 99)");
        assertThat(users.selectById("unknown").getAccess()).isNull();
        assertThat(groups.selectById("unknown").getAccess()).isNull();
        assertThat(json.readValue("99", Access.class)).isNull();
        assertThat(JsonUtils.parse("99", Access.class)).isNull();
    }

    @Test
    void sqlNullRemainsDistinctFromNormalAccess(@Autowired SqlSessionFactory sessions) {
        var handler = sessions.getConfiguration().getTypeHandlerRegistry().getTypeHandler(Access.class);
        database.query("SELECT NULL AS missing_code, 0 AS normal_code", row -> {
            assertThat(handler.getResult(row, "missing_code")).isNull();
            assertThat(handler.getResult(row, 2)).isEqualTo(Access.NORMAL);
        });
    }

    private void assertJsonMapping(Enum<?> value, int code) {
        String number = Integer.toString(code);
        assertThat(json.writeValueAsString(value)).isEqualTo(number);
        assertThat(json.readValue(number, value.getDeclaringClass())).isEqualTo(value);
        assertThat(JsonUtils.parse(number, value.getDeclaringClass())).isEqualTo(value);
    }
}
