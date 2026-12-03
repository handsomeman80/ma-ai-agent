package com.masen.maaiagent.agent;

/**
 * Agent 执行过程中的常量与固定文案。
 * <p>
 * 这些文案同时参与「执行进度」判断（例如是否提前结束），修改时需与
 * {@link ReActAgent#step()} 的返回值保持一致。
 */
public final class AgentConstants {

    /**
     * 单步执行失败时的固定前缀（{@link ReActAgent#step()} 抛出异常时返回）
     */
    public static final String STEP_FAILED_PREFIX = "步骤执行失败：";

    /**
     * 本步没有产生任何行动（模型未发起工具调用）
     */
    public static final String NO_ACTION = "思考完成 - 无需行动";

    /**
     * 连续多少步没有行动就提前结束，避免空耗 maxSteps
     */
    public static final int MAX_IDLE_STEPS = 3;

    private AgentConstants() {
    }
}
