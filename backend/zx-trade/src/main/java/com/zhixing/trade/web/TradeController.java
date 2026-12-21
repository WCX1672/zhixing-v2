package com.zhixing.trade.web;

import com.zhixing.common.security.AdminGuard;
import com.zhixing.common.security.UserContext;
import com.zhixing.common.web.Result;
import com.zhixing.trade.service.TradeService;
import com.zhixing.trade.web.dto.OrderSummaryVO;
import com.zhixing.trade.web.dto.OrderVO;
import com.zhixing.trade.web.dto.PlaceOrderRequest;
import com.zhixing.trade.web.dto.PreOrderRequest;
import com.zhixing.trade.web.dto.PreOrderVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 网关路由：/ts/** → 本服务（StripPrefix 后为 /orders/**）。
 */
@RestController
public class TradeController {

    private final TradeService tradeService;

    public TradeController(TradeService tradeService) {
        this.tradeService = tradeService;
    }

    /** 第一步：预下单，返回订单号与金额，等用户确认。 */
    @PostMapping("/orders/pre")
    public Result<PreOrderVO> prePlace(@RequestBody PreOrderRequest request) {
        return Result.ok(tradeService.prePlace(UserContext.userId(), request.courseId(), request.couponId()));
    }

    /** 第二步：确认支付，成功后自动加课。 */
    @PostMapping("/orders")
    public Result<OrderVO> place(@RequestBody PlaceOrderRequest request) {
        return Result.ok(tradeService.place(UserContext.userId(), request.orderNo()));
    }

    @GetMapping("/orders/my")
    public Result<List<OrderVO>> myOrders() {
        return Result.ok(tradeService.myOrders(UserContext.userId()));
    }

    // ---------- 管理端 ----------

    @GetMapping("/orders/admin/summary")
    public Result<OrderSummaryVO> summary() {
        AdminGuard.requireAdmin();
        return Result.ok(tradeService.summary());
    }

    @GetMapping("/orders/admin/recent")
    public Result<List<OrderVO>> recent() {
        AdminGuard.requireAdmin();
        return Result.ok(tradeService.recentOrders());
    }
}