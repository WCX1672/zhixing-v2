package com.zhixing.coupon.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.coupon.domain.CouponTemplate;
import com.zhixing.coupon.domain.UserCoupon;
import com.zhixing.coupon.repo.CouponTemplateRepository;
import com.zhixing.coupon.repo.UserCouponRepository;
import com.zhixing.coupon.web.dto.CouponPreviewVO;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class CouponServiceTest {

    private CouponTemplateRepository templateRepository;
    private UserCouponRepository userCouponRepository;
    private CouponWriter writer;
    private CouponReceivePersister persister;
    private CouponStockCache stockCache;
    private CouponService service;

    @BeforeEach
    void setUp() {
        templateRepository = mock(CouponTemplateRepository.class);
        userCouponRepository = mock(UserCouponRepository.class);
        writer = mock(CouponWriter.class);
        persister = mock(CouponReceivePersister.class);
        stockCache = new InMemoryCouponStockCache(templateRepository);
        service = new CouponService(templateRepository, userCouponRepository, stockCache, writer,
                new CouponIdGenerator(), persister);
    }

    @Test
    void cashCouponDiscountRespectsThreshold() {
        UserCoupon coupon = coupon(CouponTemplate.TYPE_CASH, "500", "80");
        assertEquals(new BigDecimal("0.00"), CouponService.discountOf(coupon, new BigDecimal("300")));
        assertEquals(new BigDecimal("80.00"), CouponService.discountOf(coupon, new BigDecimal("800")));
    }

    @Test
    void cashCouponNeverExceedsAmount() {
        UserCoupon coupon = coupon(CouponTemplate.TYPE_CASH, "0", "20");
        assertEquals(new BigDecimal("15.00"), CouponService.discountOf(coupon, new BigDecimal("15")));
    }

    @Test
    void discountCouponUsesRate() {
        UserCoupon coupon = coupon(CouponTemplate.TYPE_DISCOUNT, "0", "0.90");
        assertEquals(new BigDecimal("100.00"), CouponService.discountOf(coupon, new BigDecimal("1000")));
    }

    @Test
    void receiveDeductsStockAndRejectsDuplicate() {
        CouponTemplate template = template(1L, 2);
        when(templateRepository.findById(1L)).thenReturn(Optional.of(template));
        when(userCouponRepository.existsByUserIdAndTemplateId(1L, 1L)).thenReturn(false, true);

        service.receive(1L, 1L);
        verify(writer).submit(any(UserCoupon.class));
        assertEquals(1, stockCache.remaining(1L));

        BizException duplicate = assertThrows(BizException.class, () -> service.receive(1L, 1L));
        assertEquals(400, duplicate.getCode());
    }

    @Test
    void receiveRejectsWhenStockExhausted() {
        CouponTemplate template = template(2L, 1);
        when(templateRepository.findById(2L)).thenReturn(Optional.of(template));
        when(userCouponRepository.existsByUserIdAndTemplateId(anyLong(), anyLong())).thenReturn(false);

        service.receive(7L, 2L);
        // 库存已扣到 0，换个人来领也必须失败（防超卖）
        BizException soldOut = assertThrows(BizException.class, () -> service.receive(8L, 2L));
        assertEquals("优惠券已领完", soldOut.getMessage());
    }

    @Test
    void previewRejectsUsedCoupon() {
        UserCoupon used = coupon(CouponTemplate.TYPE_CASH, "0", "20");
        used.setStatus(UserCoupon.USED);
        when(userCouponRepository.findByIdAndUserId(10L, 1L)).thenReturn(Optional.of(used));

        assertThrows(BizException.class, () -> service.preview(1L, 10L, new BigDecimal("100")));
    }

    @Test
    void useMarksCouponUsedOnce() {
        UserCoupon coupon = coupon(CouponTemplate.TYPE_CASH, "0", "20");
        coupon.setId(30L);
        when(userCouponRepository.findByIdAndUserId(30L, 5L)).thenReturn(Optional.of(coupon));

        service.use(5L, 30L);
        assertEquals(UserCoupon.USED, coupon.getStatus());
        verify(persister).markUsed(coupon);

        // 幂等：再次核销不再写库
        service.use(5L, 30L);
        verify(persister).markUsed(coupon);
    }

    @Test
    void previewComputesPayable() {
        UserCoupon coupon = coupon(CouponTemplate.TYPE_CASH, "500", "80");
        when(userCouponRepository.findByIdAndUserId(11L, 3L)).thenReturn(Optional.of(coupon));

        CouponPreviewVO preview = service.preview(3L, 11L, new BigDecimal("1680"));
        assertEquals(new BigDecimal("80.00"), preview.discount());
        assertEquals(new BigDecimal("1600.00"), preview.payable());
    }

    @Test
    void writerIsNotTouchedWhenTemplateMissing() {
        when(templateRepository.findById(99L)).thenReturn(Optional.empty());
        assertThrows(BizException.class, () -> service.receive(1L, 99L));
        verify(writer, never()).submit(any());
    }

    private static CouponTemplate template(long id, int stock) {
        CouponTemplate template = new CouponTemplate();
        template.setId(id);
        template.setTitle("满 100 减 10");
        template.setType(CouponTemplate.TYPE_CASH);
        template.setThreshold(new BigDecimal("100"));
        template.setDiscount(new BigDecimal("10"));
        template.setTotal(stock);
        template.setStock(stock);
        template.setBeginTime(LocalDateTime.now().minusDays(1));
        template.setEndTime(LocalDateTime.now().plusDays(7));
        template.setStatus(CouponTemplate.STATUS_ON);
        return template;
    }

    private static UserCoupon coupon(String type, String threshold, String discount) {
        UserCoupon coupon = new UserCoupon();
        coupon.setId(1L);
        coupon.setUserId(1L);
        coupon.setTemplateId(1L);
        coupon.setTitle("测试券");
        coupon.setType(type);
        coupon.setThreshold(new BigDecimal(threshold));
        coupon.setDiscount(new BigDecimal(discount));
        coupon.setReceiveTime(LocalDateTime.now());
        coupon.setExpireTime(LocalDateTime.now().plusDays(7));
        return coupon;
    }
}