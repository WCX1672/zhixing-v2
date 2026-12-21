package com.zhixing.admin.service;

import com.zhixing.admin.client.AdminClient;
import com.zhixing.admin.web.dto.AdminViews;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

/** 管理端聚合服务：把各域的管理数据拼成运营视角的一屏。 */
@Service
public class AdminService {

    private final AdminClient client;

    public AdminService(AdminClient client) {
        this.client = client;
    }

    public AdminViews.Overview overview() {
        List<AdminViews.Course> courses = client.courses();
        List<AdminViews.CouponTemplate> coupons = client.coupons();
        List<AdminViews.User> users = client.users();
        AdminViews.OrderSummary orders = client.orderSummary();
        AdminViews.LearningSummary learning = client.learningSummary();
        return new AdminViews.Overview(courses.size(), coupons.size(), users.size(),
                orders == null ? 0 : orders.totalOrders(),
                orders == null ? 0 : orders.paidOrders(),
                orders == null || orders.revenue() == null ? BigDecimal.ZERO : orders.revenue(),
                learning == null ? 0 : learning.enrolledCourses(),
                learning == null ? 0 : learning.finishedLessons());
    }

    public List<AdminViews.Course> courses() {
        return client.courses();
    }

    public AdminViews.Course createCourse(Map<String, Object> body) {
        return client.createCourse(body);
    }

    public AdminViews.Course updateCourse(long id, Map<String, Object> body) {
        return client.updateCourse(id, body);
    }

    public AdminViews.Course changeCourseStatus(long id, String status) {
        return client.changeCourseStatus(id, status);
    }

    public List<AdminViews.CouponTemplate> coupons() {
        return client.coupons();
    }

    public AdminViews.CouponTemplate createCoupon(Map<String, Object> body) {
        return client.createCoupon(body);
    }

    public AdminViews.CouponTemplate updateCoupon(long id, Map<String, Object> body) {
        return client.updateCoupon(id, body);
    }

    public AdminViews.UserCoupon grantCoupon(long userId, long templateId) {
        return client.grantCoupon(userId, templateId);
    }

    public List<AdminViews.User> users() {
        return client.users();
    }

    public List<AdminViews.Order> recentOrders() {
        return client.recentOrders();
    }
}