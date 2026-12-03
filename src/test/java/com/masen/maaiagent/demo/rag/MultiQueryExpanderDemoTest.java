package com.masen.maaiagent.demo.rag;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.ai.rag.Query;
import org.springframework.boot.test.context.SpringBootTest;

import java.util.List;

@SpringBootTest
@EnabledIfEnvironmentVariable(named = "DASHSCOPE_API_KEY", matches = ".+")
class MultiQueryExpanderDemoTest {

    @Resource
    private MultiQueryExpanderDemo multiQueryExpanderDemo;

    @Test
    void expand() {
        // 电力场景：口语化问题扩展为多个规范检索式
        List<Query> queries = multiQueryExpanderDemo.expand("电费怎么越来越贵了，有啥办法省点");
        Assertions.assertNotNull(queries);
        Assertions.assertFalse(queries.isEmpty(), "查询扩展应至少返回一条检索式");
    }
}
