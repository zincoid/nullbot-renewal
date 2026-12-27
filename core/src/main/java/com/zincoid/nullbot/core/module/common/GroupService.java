package com.zincoid.nullbot.core.module.common;

import com.baomidou.mybatisplus.spring.service.IService;
import com.zincoid.nullbot.api.service.GroupOperations;
import com.zincoid.nullbot.core.platform.persistence.po.Group;

/**
 * 群记录的业务操作与持久化服务。
 * <p>Host service for group operations and persistence.</p>
 */
public interface GroupService extends GroupOperations, IService<Group> {
}
