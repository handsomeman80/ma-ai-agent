package com.masen.maaiagent.tools;

import org.springframework.ai.tool.annotation.Tool;

/**
 * 终止工具（让自主规划智能体能够合理地中断）。
 * <p>
 * 注意：工具名取自方法名 {@code doTerminate}，{@link com.masen.maaiagent.agent.ToolCallAgent}
 * 依赖该名称判断任务是否结束，请勿改名。
 */
public class TerminateTool {

    @Tool(description = """
            当用户请求已完成，或助手无法继续推进任务时，调用该工具结束本次交互。
            任务全部完成后必须调用它，否则会继续消耗步数。
            """)
    public String doTerminate() {
        return "任务结束";
    }
}
