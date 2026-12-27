package com.zincoid.nullbot.core.module.setting;

import com.baomidou.mybatisplus.spring.service.IService;
import com.zincoid.nullbot.api.service.GroupSettingOperations;
import com.zincoid.nullbot.core.platform.persistence.po.GroupSetting;

/**
 * 群设置的业务操作与持久化服务。
 * <p>Host service for group settings and persistence.</p>
 */
public interface GroupSettingService extends GroupSettingOperations, IService<GroupSetting> {
}
