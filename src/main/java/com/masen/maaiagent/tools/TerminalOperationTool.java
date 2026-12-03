package com.masen.maaiagent.tools;

import org.springframework.ai.tool.annotation.Tool;
import org.springframework.ai.tool.annotation.ToolParam;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.util.concurrent.TimeUnit;

/**
 * 终端操作工具（高危，默认不注册，需 {@code app.tools.terminal-enabled=true} 开启）。
 */
public class TerminalOperationTool {

    /**
     * 命令执行超时时间（秒），避免阻塞 Agent 循环
     */
    private static final long TIMEOUT_SECONDS = 30;

    @Tool(name = "executeTerminalCommand",
            description = "在服务器终端执行命令并返回输出。高危工具，仅用于本地调试，生产环境应保持关闭。")
    public String executeTerminalCommand(
            @ToolParam(description = "要执行的命令，例如 dir") String command) {
        StringBuilder output = new StringBuilder();
        Process process = null;
        try {
            ProcessBuilder builder = new ProcessBuilder("cmd.exe", "/c", command);
            process = builder.start();
            try (BufferedReader reader = new BufferedReader(
                    new InputStreamReader(process.getInputStream(), "GBK"))) {
                String line;
                while ((line = reader.readLine()) != null) {
                    output.append(line).append("\n");
                }
            }
            if (!process.waitFor(TIMEOUT_SECONDS, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                output.append("命令执行超时（").append(TIMEOUT_SECONDS).append(" 秒），已终止。");
                return output.toString();
            }
            int exitCode = process.exitValue();
            if (exitCode != 0) {
                output.append("命令执行失败，退出码：").append(exitCode);
            }
        } catch (IOException | InterruptedException e) {
            if (e instanceof InterruptedException) {
                Thread.currentThread().interrupt();
            }
            output.append("命令执行异常：").append(e.getMessage());
        } finally {
            if (process != null && process.isAlive()) {
                process.destroyForcibly();
            }
        }
        return output.toString();
    }
}
