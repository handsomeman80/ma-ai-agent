package com.masen.maaiagent.rag;

/**
 * 电力知识库文档元数据键。
 * <p>
 * 知识库文件命名约定：{@code 分类-主题.md}，例如 {@code 电价政策-峰谷分时与尖峰电价.md}。
 * 文件名中第一个 {@code -} 之前的部分即分类（category）。
 */
public final class PowerKbMetadata {

    /**
     * 文档分类：电价政策 / 市场规则 / 绿电绿证 / 需求响应 / 并网接入
     */
    public static final String CATEGORY = "category";

    /**
     * 文档类型：qa（问答手册）| policy（政策条文）
     */
    public static final String DOC_TYPE = "docType";

    /**
     * 原始文件名
     */
    public static final String FILENAME = "filename";

    /**
     * 资料出处（部门、文号、公告名称）
     */
    public static final String SOURCE = "source";

    /**
     * 生效日期，格式 yyyy-MM-dd
     */
    public static final String EFFECTIVE_DATE = "effectiveDate";

    /**
     * 适用范围
     */
    public static final String SCOPE = "scope";

    public static final String DOC_TYPE_QA = "qa";

    public static final String DOC_TYPE_POLICY = "policy";

    private PowerKbMetadata() {
    }
}
