package com.masen.maaiagent.tools;

import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;

class FileOperationToolTest {

    private static final String FILE_NAME = "江苏6月交易台账.txt";

    @Test
    void writeFile() {
        FileOperationTool fileOperationTool = new FileOperationTool();
        String content = "2025-06-01 日前现货均价 431.20 元/MWh，申报电量 10200 MWh";
        String result = fileOperationTool.writeFile(FILE_NAME, content);
        Assertions.assertTrue(result.contains("文件保存成功"), result);
    }

    @Test
    void readFile() {
        FileOperationTool fileOperationTool = new FileOperationTool();
        fileOperationTool.writeFile(FILE_NAME, "江苏6月交易台账：合约电量 10000 MWh");
        String result = fileOperationTool.readFile(FILE_NAME);
        Assertions.assertTrue(result.contains("10000 MWh"), result);
    }

    @Test
    void readNotExistFile() {
        FileOperationTool fileOperationTool = new FileOperationTool();
        String result = fileOperationTool.readFile("不存在的台账.txt");
        Assertions.assertTrue(result.contains("文件读取失败"), result);
    }
}
