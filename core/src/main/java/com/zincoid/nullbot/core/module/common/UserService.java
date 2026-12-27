package com.zincoid.nullbot.core.module.common;

import com.baomidou.mybatisplus.spring.service.IService;
import com.zincoid.nullbot.api.service.UserOperations;
import com.zincoid.nullbot.core.platform.persistence.po.User;

/**
 * 用户记录的业务操作与持久化服务。
 * <p>Host service for user operations and persistence.</p>
 */
public interface UserService extends UserOperations, IService<User> {
}
