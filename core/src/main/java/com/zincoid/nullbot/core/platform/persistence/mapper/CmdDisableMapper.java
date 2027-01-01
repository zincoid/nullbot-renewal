package com.zincoid.nullbot.core.platform.persistence.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.zincoid.nullbot.core.platform.persistence.po.CmdDisable;
import org.apache.ibatis.annotations.Mapper;

@Mapper
public interface CmdDisableMapper extends BaseMapper<CmdDisable> {

    /**
     * 新增规则或替换临时规则的到期时间，永久规则保持不变。
     * <p>Inserts a rule or replaces its expiry only if the existing rule is temporary.</p>
     *
     * @param rule the requested restriction
     */
    void upsert(CmdDisable rule);

    /**
     * 在写入事务中按业务键取回实际生效的编号和期限。
     * <p>Reads back the stored rule by its business key in the transaction that wrote it.</p>
     *
     * @param rule the requested restriction
     * @return the stored rule, including its original id on renewal
     */
    CmdDisable selectStored(CmdDisable rule);
}
