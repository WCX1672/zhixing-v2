package com.zhixing.coupon.web;

import com.zhixing.common.security.AdminGuard;
import com.zhixing.common.security.UserContext;
import com.zhixing.common.web.Result;
import com.zhixing.coupon.service.CouponService;
import com.zhixing.coupon.service.CouponWriter;
import com.zhixing.coupon.web.dto.AdminTemplateRequest;
import com.zhixing.coupon.web.dto.AdminTemplateVO;
import com.zhixing.coupon.web.dto.CouponPreviewRequest;
import com.zhixing.coupon.web.dto.CouponPreviewVO;
import com.zhixing.coupon.web.dto.CouponTemplateVO;
import com.zhixing.coupon.web.dto.GrantCouponRequest;
import com.zhixing.coupon.web.dto.UserCouponVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.math.BigDecimal;
import java.util.List;

/**
 * 网关路由：/cp/** → 本服务（StripPrefix 后为 /coupons/**）。
 */
@RestController
public class CouponController {

    private final CouponService couponService;
    private final CouponWriter couponWriter;

    public CouponController(CouponService couponService, CouponWriter couponWriter) {
        this.couponService = couponService;
        this.couponWriter = couponWriter;
    }

    /** 可领取的券（含当前用户是否已领）。 */
    @GetMapping("/coupons")
    public Result<List<CouponTemplateVO>> available() {
        return Result.ok(couponService.available(UserContext.userId()));
    }

    @PostMapping("/coupons/{id}/receive")
    public Result<UserCouponVO> receive(@PathVariable long id) {
        return Result.ok(couponService.receive(UserContext.userId(), id));
    }

    @GetMapping("/coupons/my")
    public Result<List<UserCouponVO>> my(@RequestParam(required = false) String status) {
        return Result.ok(couponService.my(UserContext.userId(), status));
    }

    /** 下单试算，交易域预下单时调用。 */
    @PostMapping("/coupons/{id}/preview")
    public Result<CouponPreviewVO> preview(@PathVariable long id, @RequestBody CouponPreviewRequest request) {
        BigDecimal amount = request == null ? null : request.amount();
        return Result.ok(couponService.preview(UserContext.userId(), id, amount));
    }

    /** 核销，支付成功后由交易域调用。 */
    @PostMapping("/coupons/{id}/use")
    public Result<UserCouponVO> use(@PathVariable long id) {
        return Result.ok(couponService.use(UserContext.userId(), id));
    }

    /** 演示用：立即把待写券落库。 */
    @PostMapping("/coupons/flush")
    public Result<Integer> flush() {
        int pending = couponWriter.pendingCount();
        couponWriter.flushAll();
        return Result.ok(pending);
    }

    // ---------- 管理端 ----------

    @GetMapping("/coupons/admin/templates")
    public Result<List<AdminTemplateVO>> adminTemplates() {
        AdminGuard.requireAdmin();
        return Result.ok(couponService.adminTemplates());
    }

    @PostMapping("/coupons/admin/templates")
    public Result<AdminTemplateVO> createTemplate(@RequestBody AdminTemplateRequest request) {
        AdminGuard.requireAdmin();
        return Result.ok(couponService.createTemplate(request));
    }

    @PutMapping("/coupons/admin/templates/{id}")
    public Result<AdminTemplateVO> updateTemplate(@PathVariable long id,
                                                  @RequestBody AdminTemplateRequest request) {
        AdminGuard.requireAdmin();
        return Result.ok(couponService.updateTemplate(id, request));
    }

    /** 给指定用户发券（运营补偿/活动发放）。 */
    @PostMapping("/coupons/admin/grant")
    public Result<UserCouponVO> grant(@RequestBody GrantCouponRequest request) {
        AdminGuard.requireAdmin();
        return Result.ok(couponService.grant(request.userId(), request.templateId()));
    }
}