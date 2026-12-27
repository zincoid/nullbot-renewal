package com.zincoid.nullbot.core.module.setting;

import com.baomidou.mybatisplus.spring.service.IService;
import com.zincoid.nullbot.api.service.UserSettingOperations;
import com.zincoid.nullbot.core.platform.persistence.po.UserSetting;

/**
 * 用户设置的业务操作与持久化服务。
 * <p>Host service for user settings and persistence.</p>
 */
public interface UserSettingService extends UserSettingOperations, IService<UserSetting> {
}
