package com.zincoid.nullbot.core.module.file;

import com.baomidou.mybatisplus.spring.service.IService;
import com.zincoid.nullbot.api.service.FileOperations;
import com.zincoid.nullbot.core.platform.persistence.po.File;

/**
 * 文件的业务操作与持久化服务。
 * <p>Host service for file operations and persistence.</p>
 */
public interface FileService extends FileOperations, IService<File> {
}
