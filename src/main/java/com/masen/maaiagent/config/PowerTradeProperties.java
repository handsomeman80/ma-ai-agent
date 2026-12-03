package com.masen.maaiagent.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 电力交易决策 Agent 配置。
 */
@Data
@Component
@ConfigurationProperties(prefix = "app.trade")
public class PowerTradeProperties {

    /**
     * Agent 最大执行步数（ReAct 循环上限，控制调用成本）
     */
    private int maxSteps = 12;

    /**
     * 支持的业务区域白名单（用于入参校验）
     */
    private List<String> regionWhitelist = new ArrayList<>(List.of("江苏", "广东", "山东", "浙江", "蒙西"));

    /**
     * 外部数据源配置，未配置时工具会退回内置样例数据并标注 dataSource=sample
     */
    private final DataProperties data = new DataProperties();

    /**
     * 判断区域是否在白名单内。
     */
    public boolean isRegionSupported(String region) {
        return region != null && regionWhitelist.stream().anyMatch(item -> item.equals(region.trim()));
    }

    @Data
    public static class DataProperties {

        /**
         * 现货电价查询接口地址
         */
        private String spotPriceUrl;

        /**
         * 负荷预测查询接口地址
         */
        private String loadForecastUrl;

        /**
         * 数据接口鉴权 Key
         */
        private String apiKey;
    }
}
