package com.masen.maaiagent.agent;

import lombok.Data;
import lombok.EqualsAndHashCode;
import lombok.extern.slf4j.Slf4j;

/**
 * ReAct (Reasoning and Acting) 模式的代理抽象类
 * 实现了思考-行动的循环模式
 */
@EqualsAndHashCode(callSuper = true)
@Data
@Slf4j
public abstract class ReActAgent extends BaseAgent {

    /**
     * 处理当前状态并决定下一步行动
     *
     * @return 是否需要执行行动，true表示需要执行，false表示不需要执行
     */
    public abstract boolean think();

    /**
     * 执行决定的行动
     *
     * @return 行动执行结果
     */
    public abstract String act();

    /**
     * 执行单个步骤：思考和行动
     *
     * @return 步骤执行结果
     */
    @Override
    public String step() {
        try {
            // 先思考
            boolean shouldAct = think();
            if (!shouldAct) {
                return noActionResult();
            }
            // 再行动
            return act();
        } catch (Exception e) {
            // 记录异常日志
            log.error("{} 步骤执行失败", getName(), e);
            return AgentConstants.STEP_FAILED_PREFIX + e.getMessage();
        }
    }

    /**
     * 本步不需要行动时返回给上层的文本。
     * <p>
     * 默认返回"无需行动"；子类可覆盖为模型的最终答复（例如交易决策结论），
     * 这样结论能通过 SSE 回传给前端，而不是被吞掉。
     *
     * @return 步骤结果文本
     */
    protected String noActionResult() {
        return AgentConstants.NO_ACTION;
    }

}
