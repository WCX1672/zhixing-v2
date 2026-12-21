package com.zhixing.interaction.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.interaction.web.dto.RankingVO;

/**
 * 排行榜查询入口。周期语义与展示结构由接口固定，底层实现可换：
 * <ul>
 *   <li>本地默认：按积分流水聚合 + 30 秒快照（{@link RankingService}）</li>
 *   <li>容器/生产：Redis ZSet 增量维护（RedisRankingService）</li>
 * </ul>
 */
public interface RankingQuery {

    String WEEK = "WEEK";
    String MONTH = "MONTH";
    String ALL = "ALL";

    RankingVO ranking(String period, int size);

    /** 统一周期入参，非法周期直接拒绝，避免缓存/键名被随意构造。 */
    static String normalize(String period) {
        String value = (period == null || period.isBlank()) ? WEEK : period.trim().toUpperCase();
        if (!WEEK.equals(value) && !MONTH.equals(value) && !ALL.equals(value)) {
            throw BizException.badRequest("不支持的榜单周期: " + period);
        }
        return value;
    }
}