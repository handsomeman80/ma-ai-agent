package com.masen.maaiagent.constant;

/**
 * 文件常量。
 */
public interface FileConstant {

    /**
     * 文件保存根目录
     */
    String FILE_SAVE_DIR = System.getProperty("user.dir") + "/tmp/power";

    /**
     * 交易决策报告输出目录
     */
    String REPORT_DIR = FILE_SAVE_DIR + "/report";
}
