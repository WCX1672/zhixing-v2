package com.zhixing.trade.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.mq.event.OrderPaidEvent;
import com.zhixing.trade.client.CouponClient;
import com.zhixing.trade.client.CourseClient;
import com.zhixing.trade.domain.CourseOrder;
import com.zhixing.trade.mq.OrderPaidPublisher;
import com.zhixing.trade.repo.CourseOrderRepository;
import com.zhixing.trade.web.dto.OrderSummaryVO;
import com.zhixing.trade.web.dto.OrderVO;
import com.zhixing.trade.web.dto.PreOrderVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * 交易领域服务。下单分两步：预下单锁定价格 → 用户确认后才置为已支付并加课。
 * 优惠券只在预下单时试算、支付成功后核销，金额始终以券服务返回为准。
 */
@Service
public class TradeService {

    private static final Logger log = LoggerFactory.getLogger(TradeService.class);
    private static final DateTimeFormatter ORDER_NO_FORMAT = DateTimeFormatter.ofPattern("yyyyMMddHHmmss");
    private static final int PRE_ORDER_MINUTES = 15;

    private final CourseOrderRepository repository;
    private final CourseClient courseClient;
    private final CouponClient couponClient;
    private final OrderPaidPublisher orderPaidPublisher;

    public TradeService(CourseOrderRepository repository, CourseClient courseClient,
                        CouponClient couponClient, OrderPaidPublisher orderPaidPublisher) {
        this.repository = repository;
        this.courseClient = courseClient;
        this.couponClient = couponClient;
        this.orderPaidPublisher = orderPaidPublisher;
    }

    public PreOrderVO prePlace(long userId, long courseId, Long couponId) {
        if (courseId <= 0) {
            throw BizException.badRequest("课程 ID 不能为空");
        }
        if (repository.existsByUserIdAndCourseIdAndStatus(userId, courseId, CourseOrder.PAID)) {
            throw BizException.badRequest("你已购买该课程，无需重复下单");
        }
        CourseClient.CourseInfo course = courseClient.detail(courseId);

        BigDecimal amount = course.price();
        BigDecimal discount = BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        Long usedCouponId = null;
        if (couponId != null && couponId > 0) {
            CouponClient.Preview preview = couponClient.preview(couponId, course.price());
            amount = preview.payable();
            discount = preview.discount();
            usedCouponId = preview.couponId();
        }

        CourseOrder order = new CourseOrder();
        order.setOrderNo(nextOrderNo());
        order.setUserId(userId);
        order.setCourseId(course.id());
        order.setCourseName(course.name());
        order.setAmount(amount);
        order.setCouponId(usedCouponId);
        order.setDiscount(discount);
        order.setStatus(CourseOrder.PRE_PLACED);
        order.setExpireTime(LocalDateTime.now().plusMinutes(PRE_ORDER_MINUTES));
        repository.save(order);
        log.info("预下单成功 user={} order={} course={} amount={} coupon={}",
                userId, order.getOrderNo(), courseId, amount, usedCouponId);
        return new PreOrderVO(order.getOrderNo(), order.getCourseId(), order.getCourseName(),
                order.getAmount(), order.getCouponId(), order.getDiscount(), order.getExpireTime());
    }

    public OrderVO place(long userId, String orderNo) {
        if (orderNo == null || orderNo.isBlank()) {
            throw BizException.badRequest("订单号不能为空");
        }
        CourseOrder order = repository.findByOrderNoAndUserId(orderNo.trim(), userId)
                .orElseThrow(() -> BizException.notFound("订单不存在"));
        if (CourseOrder.PAID.equals(order.getStatus())) {
            throw BizException.badRequest("订单已支付，请勿重复提交");
        }
        if (!CourseOrder.PRE_PLACED.equals(order.getStatus())) {
            throw BizException.badRequest("订单状态不允许支付: " + order.getStatus());
        }
        if (order.getExpireTime().isBefore(LocalDateTime.now())) {
            order.setStatus(CourseOrder.CANCELLED);
            repository.save(order);
            throw BizException.badRequest("订单已超时，请重新下单");
        }
        order.setStatus(CourseOrder.PAID);
        order.setPayTime(LocalDateTime.now());
        repository.save(order);

        // 券核销/加课/积分都不是支付主链路的一部分：失败由各自消费方重试或补偿
        orderPaidPublisher.orderPaid(new OrderPaidEvent(userId, order.getOrderNo(),
                order.getCourseId(), order.getCourseName(), order.getCouponId()));
        log.info("下单成功 user={} order={} course={} amount={}", userId, order.getOrderNo(),
                order.getCourseId(), order.getAmount());
        return toVO(order);
    }

    public List<OrderVO> myOrders(long userId) {
        return repository.findByUserIdOrderByIdDesc(userId).stream().map(TradeService::toVO).toList();
    }

    public OrderSummaryVO summary() {
        return new OrderSummaryVO(repository.count(), repository.countByStatus(CourseOrder.PAID),
                repository.sumAmountByStatus(CourseOrder.PAID));
    }

    /** 管理端最近订单，按下单时间倒序。 */
    public List<OrderVO> recentOrders() {
        return repository.findTop20ByOrderByIdDesc().stream().map(TradeService::toVO).toList();
    }

    private static String nextOrderNo() {
        return "ZX" + LocalDateTime.now().format(ORDER_NO_FORMAT)
                + String.format("%06d", ThreadLocalRandom.current().nextInt(1_000_000));
    }

    private static OrderVO toVO(CourseOrder order) {
        return new OrderVO(order.getOrderNo(), order.getCourseId(), order.getCourseName(),
                order.getAmount(), order.getCouponId(), order.getDiscount(), order.getStatus(),
                order.getCreateTime(), order.getPayTime());
    }
}