package com.zhixing.coupon.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.coupon.domain.CouponTemplate;
import com.zhixing.coupon.domain.UserCoupon;
import com.zhixing.coupon.repo.CouponTemplateRepository;
import com.zhixing.coupon.repo.UserCouponRepository;
import com.zhixing.coupon.web.dto.AdminTemplateRequest;
import com.zhixing.coupon.web.dto.AdminTemplateVO;
import com.zhixing.coupon.web.dto.CouponPreviewVO;
import com.zhixing.coupon.web.dto.CouponTemplateVO;
import com.zhixing.coupon.web.dto.UserCouponVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * 优惠券领域服务。
 * <p>
 * 领取链路：校验 → 内存原子扣库存 → 组装用户券（ID 应用侧生成）→ 异步落库。
 * 库存与落库解耦，突发流量下只打内存；落库失败自动回补库存，不产生「扣了库存没发券」。
 */
@Service
public class CouponService {

    private static final Logger log = LoggerFactory.getLogger(CouponService.class);

    private final CouponTemplateRepository templateRepository;
    private final UserCouponRepository userCouponRepository;
    private final CouponStockCache stockCache;
    private final CouponWriter writer;
    private final CouponIdGenerator idGenerator;
    private final CouponReceivePersister persister;

    public CouponService(CouponTemplateRepository templateRepository,
                         UserCouponRepository userCouponRepository,
                         CouponStockCache stockCache,
                         CouponWriter writer,
                         CouponIdGenerator idGenerator,
                         CouponReceivePersister persister) {
        this.templateRepository = templateRepository;
        this.userCouponRepository = userCouponRepository;
        this.stockCache = stockCache;
        this.writer = writer;
        this.idGenerator = idGenerator;
        this.persister = persister;
    }

    /** 可领取的券模板（在有效期内、已上架）。 */
    public List<CouponTemplateVO> available(long userId) {
        LocalDateTime now = LocalDateTime.now();
        return templateRepository.findByStatusOrderByIdAsc(CouponTemplate.STATUS_ON).stream()
                .filter(template -> !now.isBefore(template.getBeginTime()) && !now.isAfter(template.getEndTime()))
                .map(template -> new CouponTemplateVO(template.getId(), template.getTitle(), template.getType(),
                        template.getThreshold(), template.getDiscount(), stockCache.remaining(template.getId()),
                        template.getBeginTime(), template.getEndTime(), received(userId, template.getId())))
                .toList();
    }

    public UserCouponVO receive(long userId, long templateId) {
        CouponTemplate template = templateRepository.findById(templateId)
                .orElseThrow(() -> BizException.notFound("优惠券不存在"));
        LocalDateTime now = LocalDateTime.now();
        if (!CouponTemplate.STATUS_ON.equals(template.getStatus())) {
            throw BizException.badRequest("优惠券已下架");
        }
        if (now.isBefore(template.getBeginTime()) || now.isAfter(template.getEndTime())) {
            throw BizException.badRequest("不在领取时间内");
        }
        if (received(userId, templateId)) {
            throw BizException.badRequest("你已领取过该优惠券");
        }
        // 这里只动内存，DB 不参与抢券
        if (!stockCache.tryDeduct(templateId)) {
            throw BizException.badRequest("优惠券已领完");
        }
        UserCoupon coupon = newCoupon(userId, template, now);
        writer.submit(coupon);
        log.info("领券成功 user={} template={} coupon={}", userId, templateId, coupon.getId());
        return toVO(coupon);
    }

    // ---------- 管理端 ----------

    public List<AdminTemplateVO> adminTemplates() {
        return templateRepository.findAllByOrderByIdAsc().stream().map(CouponService::toAdminVO).toList();
    }

    public AdminTemplateVO createTemplate(AdminTemplateRequest request) {
        CouponTemplate template = new CouponTemplate();
        applyTemplate(template, request, true);
        CouponTemplate saved = templateRepository.save(template);
        // 改库存后必须重置缓存，否则内存闸门还在用旧值
        stockCache.reset(saved.getId(), saved.getStock());
        return toAdminVO(saved);
    }

    public AdminTemplateVO updateTemplate(long id, AdminTemplateRequest request) {
        CouponTemplate template = templateRepository.findById(id)
                .orElseThrow(() -> BizException.notFound("优惠券不存在"));
        applyTemplate(template, request, false);
        CouponTemplate saved = templateRepository.save(template);
        stockCache.reset(saved.getId(), saved.getStock());
        return toAdminVO(saved);
    }

    /** 管理端给指定用户发券：同步落库，便于运营立刻查到发放结果。 */
    public UserCouponVO grant(long userId, long templateId) {
        CouponTemplate template = templateRepository.findById(templateId)
                .orElseThrow(() -> BizException.notFound("优惠券不存在"));
        if (userCouponRepository.existsByUserIdAndTemplateId(userId, templateId)) {
            throw BizException.badRequest("该用户已领取过这张券");
        }
        if (!stockCache.tryDeduct(templateId)) {
            throw BizException.badRequest("优惠券已领完");
        }
        UserCoupon coupon = newCoupon(userId, template, LocalDateTime.now());
        try {
            persister.persist(coupon);
        } catch (Exception ex) {
            stockCache.restore(templateId);
            throw BizException.badRequest("发券失败，请稍后重试");
        }
        log.info("管理端发券 user={} template={} coupon={}", userId, templateId, coupon.getId());
        return toVO(coupon);
    }

    private UserCoupon newCoupon(long userId, CouponTemplate template, LocalDateTime now) {
        UserCoupon coupon = new UserCoupon();
        coupon.setId(idGenerator.next());
        coupon.setUserId(userId);
        coupon.setTemplateId(template.getId());
        coupon.setTitle(template.getTitle());
        coupon.setType(template.getType());
        coupon.setThreshold(template.getThreshold());
        coupon.setDiscount(template.getDiscount());
        coupon.setStatus(UserCoupon.UNUSED);
        coupon.setReceiveTime(now);
        coupon.setExpireTime(template.getEndTime());
        return coupon;
    }

    private static void applyTemplate(CouponTemplate template, AdminTemplateRequest request, boolean creating) {
        if (request == null) {
            throw BizException.badRequest("优惠券信息不能为空");
        }
        if (creating || request.title() != null) {
            if (request.title() == null || request.title().isBlank()) {
                throw BizException.badRequest("优惠券标题不能为空");
            }
            template.setTitle(request.title().trim());
        }
        if (request.type() != null && !request.type().isBlank()) {
            String type = request.type().trim().toUpperCase();
            if (!CouponTemplate.TYPE_CASH.equals(type) && !CouponTemplate.TYPE_DISCOUNT.equals(type)) {
                throw BizException.badRequest("优惠券类型只支持 CASH / DISCOUNT");
            }
            template.setType(type);
        }
        if (request.threshold() != null) {
            template.setThreshold(request.threshold().max(BigDecimal.ZERO));
        }
        if (request.discount() != null) {
            if (request.discount().signum() <= 0) {
                throw BizException.badRequest("优惠力度必须大于 0");
            }
            template.setDiscount(request.discount());
        }
        if (request.total() != null) {
            template.setTotal(Math.max(request.total(), 0));
        }
        if (request.stock() != null) {
            template.setStock(Math.max(request.stock(), 0));
        } else if (creating) {
            template.setStock(template.getTotal());
        }
        if (request.beginTime() != null) {
            template.setBeginTime(request.beginTime());
        }
        if (request.endTime() != null) {
            template.setEndTime(request.endTime());
        }
        if (template.getEndTime().isBefore(template.getBeginTime())) {
            throw BizException.badRequest("结束时间不能早于开始时间");
        }
        if (request.status() != null && !request.status().isBlank()) {
            String status = request.status().trim().toUpperCase();
            if (!CouponTemplate.STATUS_ON.equals(status) && !CouponTemplate.STATUS_OFF.equals(status)) {
                throw BizException.badRequest("优惠券状态只支持 ON / OFF");
            }
            template.setStatus(status);
        }
    }

    /** 我的券。未落库的部分与库内结果合并，保证领取后立刻可见。 */
    public List<UserCouponVO> my(long userId, String status) {
        LocalDateTime now = LocalDateTime.now();
        List<UserCoupon> all = new ArrayList<>(userCouponRepository.findByUserIdOrderByIdDesc(userId));
        for (UserCoupon pending : writer.pendingOf(userId)) {
            boolean exists = all.stream().anyMatch(coupon -> coupon.getId().equals(pending.getId()));
            if (!exists) {
                all.add(pending);
            }
        }
        return all.stream()
                .peek(coupon -> markExpired(coupon, now))
                .filter(coupon -> status == null || status.isBlank() || coupon.getStatus().equalsIgnoreCase(status))
                .sorted(Comparator.comparing(UserCoupon::getId).reversed())
                .map(CouponService::toVO)
                .toList();
    }

    /** 下单试算：只校验与计算，不核销。 */
    public CouponPreviewVO preview(long userId, long couponId, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw BizException.badRequest("订单金额不合法");
        }
        writer.flushUser(userId);
        UserCoupon coupon = requireUsable(userId, couponId);
        BigDecimal discount = discountOf(coupon, amount);
        BigDecimal payable = amount.subtract(discount).max(BigDecimal.ZERO);
        return new CouponPreviewVO(couponId, coupon.getTitle(), amount, discount, payable);
    }

    /** 核销：支付成功后调用，重复调用直接返回已核销结果（幂等）。 */
    public UserCouponVO use(long userId, long couponId) {
        writer.flushUser(userId);
        UserCoupon coupon = userCouponRepository.findByIdAndUserId(couponId, userId)
                .orElseThrow(() -> BizException.notFound("优惠券不存在"));
        if (UserCoupon.USED.equals(coupon.getStatus())) {
            return toVO(coupon);
        }
        LocalDateTime now = LocalDateTime.now();
        if (now.isAfter(coupon.getExpireTime())) {
            coupon.setStatus(UserCoupon.EXPIRED);
            persister.markUsed(coupon);
            throw BizException.badRequest("优惠券已过期");
        }
        coupon.setStatus(UserCoupon.USED);
        coupon.setUseTime(now);
        persister.markUsed(coupon);
        log.info("核销优惠券 user={} coupon={} template={}", userId, couponId, coupon.getTemplateId());
        return toVO(coupon);
    }

    /**
     * 计算优惠金额：满减券直接减（不超过订单金额），折扣券按 (1 - 折扣率) 折算。
     */
    public static BigDecimal discountOf(UserCoupon coupon, BigDecimal amount) {
        if (amount == null || amount.signum() <= 0 || amount.compareTo(coupon.getThreshold()) < 0) {
            return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
        }
        if (CouponTemplate.TYPE_DISCOUNT.equals(coupon.getType())) {
            BigDecimal rate = coupon.getDiscount();
            if (rate.signum() <= 0 || rate.compareTo(BigDecimal.ONE) >= 0) {
                return BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP);
            }
            return amount.multiply(BigDecimal.ONE.subtract(rate)).setScale(2, RoundingMode.HALF_UP);
        }
        return coupon.getDiscount().min(amount).setScale(2, RoundingMode.HALF_UP);
    }

    private UserCoupon requireUsable(long userId, long couponId) {
        UserCoupon coupon = userCouponRepository.findByIdAndUserId(couponId, userId)
                .orElseThrow(() -> BizException.notFound("优惠券不存在"));
        if (UserCoupon.USED.equals(coupon.getStatus())) {
            throw BizException.badRequest("优惠券已使用");
        }
        if (!coupon.usable(LocalDateTime.now())) {
            throw BizException.badRequest("优惠券已过期");
        }
        return coupon;
    }

    private boolean received(long userId, long templateId) {
        if (userCouponRepository.existsByUserIdAndTemplateId(userId, templateId)) {
            return true;
        }
        return writer.pendingOf(userId).stream().anyMatch(coupon -> coupon.getTemplateId() == templateId);
    }

    private static void markExpired(UserCoupon coupon, LocalDateTime now) {
        if (UserCoupon.UNUSED.equals(coupon.getStatus()) && now.isAfter(coupon.getExpireTime())) {
            coupon.setStatus(UserCoupon.EXPIRED);
        }
    }

    private static UserCouponVO toVO(UserCoupon coupon) {
        return new UserCouponVO(coupon.getId(), coupon.getTemplateId(), coupon.getTitle(), coupon.getType(),
                coupon.getThreshold(), coupon.getDiscount(), coupon.getStatus(), coupon.getReceiveTime(),
                coupon.getExpireTime(), coupon.getUseTime());
    }

    private static AdminTemplateVO toAdminVO(CouponTemplate template) {
        return new AdminTemplateVO(template.getId(), template.getTitle(), template.getType(),
                template.getThreshold(), template.getDiscount(), template.getTotal(), template.getStock(),
                template.getBeginTime(), template.getEndTime(), template.getStatus());
    }
}