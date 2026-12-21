package com.zhixing.interaction.service;

/**
 * 积分成功入账的进程内事件（只在互动域内部流转）。
 * <p>
 * 排行榜实现订阅它做增量更新：数据库是流水的事实来源，Redis 只是读加速视图。
 */
public record PointsGrantedEvent(long userId, int points) {
}