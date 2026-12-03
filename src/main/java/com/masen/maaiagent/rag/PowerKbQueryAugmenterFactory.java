package com.masen.maaiagent.rag;

import org.springframework.ai.chat.prompt.PromptTemplate;
import org.springframework.ai.rag.generation.augmentation.ContextualQueryAugmenter;

/**
 * 上下文查询增强器工厂：检索不到内容时的兜底话术。
 */
public final class PowerKbQueryAugmenterFactory {

    private PowerKbQueryAugmenterFactory() {
    }

    public static ContextualQueryAugmenter createInstance() {
        PromptTemplate emptyContextPromptTemplate = new PromptTemplate("""
                你应该输出下面的内容：
                抱歉，电力行业知识库中暂未收录该问题，我无法给出可靠答复。
                建议以当地发改委（能源局）、电网公司营业厅或电力交易中心的最新公告为准，也可拨打 95598 咨询。
                你也可以换个问法，例如说明所在省份、电压等级、用户类别（居民/一般工商业/大工业）和具体业务场景。
                """);
        return ContextualQueryAugmenter.builder()
                .allowEmptyContext(false)
                .emptyContextPromptTemplate(emptyContextPromptTemplate)
                .build();
    }
}
