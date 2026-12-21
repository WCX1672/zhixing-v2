package com.zhixing.admin.web;

import com.zhixing.admin.service.AdminService;
import com.zhixing.admin.web.dto.AdminViews;
import com.zhixing.common.security.AdminGuard;
import com.zhixing.common.web.Result;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.Map;

/**
 * 网关路由：/ar/** → 本服务（StripPrefix 后为 /admin/**）。
 * 所有接口统一走 AdminGuard，未登录返回 401，非管理员返回 403。
 */
@RestController
public class AdminController {

    private final AdminService adminService;

    public AdminController(AdminService adminService) {
        this.adminService = adminService;
    }

    @GetMapping("/admin/overview")
    public Result<AdminViews.Overview> overview() {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.overview());
    }

    @GetMapping("/admin/courses")
    public Result<List<AdminViews.Course>> courses() {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.courses());
    }

    @PostMapping("/admin/courses")
    public Result<AdminViews.Course> createCourse(@RequestBody Map<String, Object> body) {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.createCourse(body));
    }

    @PutMapping("/admin/courses/{id}")
    public Result<AdminViews.Course> updateCourse(@PathVariable long id,
                                                  @RequestBody Map<String, Object> body) {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.updateCourse(id, body));
    }

    @PostMapping("/admin/courses/{id}/status")
    public Result<AdminViews.Course> changeCourseStatus(@PathVariable long id,
                                                        @RequestParam String status) {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.changeCourseStatus(id, status));
    }

    @GetMapping("/admin/coupons")
    public Result<List<AdminViews.CouponTemplate>> coupons() {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.coupons());
    }

    @PostMapping("/admin/coupons")
    public Result<AdminViews.CouponTemplate> createCoupon(@RequestBody Map<String, Object> body) {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.createCoupon(body));
    }

    @PutMapping("/admin/coupons/{id}")
    public Result<AdminViews.CouponTemplate> updateCoupon(@PathVariable long id,
                                                          @RequestBody Map<String, Object> body) {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.updateCoupon(id, body));
    }

    /** 发券：把指定券模板发给指定用户，库存与唯一约束由券服务保证。 */
    @PostMapping("/admin/coupons/{id}/grant")
    public Result<AdminViews.UserCoupon> grantCoupon(@PathVariable long id,
                                                     @RequestParam long userId) {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.grantCoupon(userId, id));
    }

    @GetMapping("/admin/users")
    public Result<List<AdminViews.User>> users() {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.users());
    }

    @GetMapping("/admin/orders")
    public Result<List<AdminViews.Order>> orders() {
        AdminGuard.requireAdmin();
        return Result.ok(adminService.recentOrders());
    }
}