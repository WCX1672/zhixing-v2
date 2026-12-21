package com.zhixing.admin.web.dto;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/** 管理端在 BFF 层复用的视图定义，字段与各域 V1 接口保持一致。 */
public final class AdminViews {

    private AdminViews() {
    }

    public record Course(long id, String name, String summary, BigDecimal price, int lessonCount,
                         String level, String status) {
    }

    public record CouponTemplate(long id, String title, String type, BigDecimal threshold, BigDecimal discount,
                                 int total, int stock, LocalDateTime beginTime, LocalDateTime endTime,
                                 String status) {
    }

    public record UserCoupon(long id, long templateId, String title, String type, BigDecimal threshold,
                             BigDecimal discount, String status, LocalDateTime receiveTime,
                             LocalDateTime expireTime, LocalDateTime useTime) {
    }

    public record User(long id, String phone, String name, String role, LocalDateTime createTime) {
    }

    public record Order(String orderNo, long courseId, String courseName, BigDecimal amount, Long couponId,
                        BigDecimal discount, String status, LocalDateTime createTime, LocalDateTime payTime) {
    }

    public record OrderSummary(long totalOrders, long paidOrders, BigDecimal revenue) {
    }

    public record LearningSummary(long enrolledCourses, long learningRecords, long finishedLessons) {
    }

    /** 概览页一次拿到的聚合数据。 */
    public record Overview(int courses, int coupons, int users, long totalOrders, long paidOrders,
                           BigDecimal revenue, long enrolledCourses, long finishedLessons) {
    }
}