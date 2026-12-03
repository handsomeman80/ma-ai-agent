package com.masen.maaiagent.tools;

import lombok.extern.slf4j.Slf4j;
import org.springframework.core.io.ClassPathResource;
import org.springframework.util.StreamUtils;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/**
 * 内置样例数据读取工具（供各电力数据工具复用）。
 * <p>
 * 样例数据仅用于无外部数据接口时的功能演示，业务上必须明确告知调用方数据来源。
 */
@Slf4j
final class PowerDataLoader {

    private PowerDataLoader() {
    }

    /**
     * 读取 CSV（首行表头、# 注释行会被跳过）。
     */
    static List<String[]> readCsv(String classpath) {
        List<String[]> rows = new ArrayList<>();
        // 显式使用本类的类加载器：Agent 在异步线程执行时，线程上下文类加载器
        // 可能不是应用类加载器（如 ForkJoinPool 公共池），会导致 fat jar 内资源读不到
        ClassPathResource resource = new ClassPathResource(classpath, PowerDataLoader.class.getClassLoader());
        if (!resource.exists()) {
            log.warn("样例数据文件不存在：{}（请确认已随 classpath 打包）", classpath);
            return rows;
        }
        String content;
        try (InputStream inputStream = resource.getInputStream()) {
            content = StreamUtils.copyToString(inputStream, StandardCharsets.UTF_8);
        } catch (IOException e) {
            log.warn("样例数据文件读取失败：{}，原因：{}", classpath, e.getMessage());
            return rows;
        }
        boolean firstRow = true;
        for (String line : content.split("\\R")) {
            String trimmed = line.trim();
            if (trimmed.isEmpty() || trimmed.startsWith("#")) {
                continue;
            }
            if (firstRow) {
                firstRow = false;
                continue;
            }
            rows.add(trimmed.split(","));
        }
        log.debug("样例数据 {} 载入 {} 行", classpath, rows.size());
        return rows;
    }

    /**
     * 保留两位小数。
     */
    static double round(double value) {
        return Math.round(value * 100.0) / 100.0;
    }

    /**
     * 解析 double，失败返回默认值。
     */
    static double parseDouble(String value, double defaultValue) {
        try {
            return Double.parseDouble(value.trim());
        } catch (Exception e) {
            return defaultValue;
        }
    }
}
