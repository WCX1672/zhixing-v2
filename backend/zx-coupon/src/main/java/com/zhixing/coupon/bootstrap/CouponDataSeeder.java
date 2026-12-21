package com.zhixing.coupon.bootstrap;

import com.zhixing.coupon.domain.CouponTemplate;
import com.zhixing.coupon.repo.CouponTemplateRepository;
import com.zhixing.coupon.service.CouponStockCache;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 演示券模板。库存预热交给 CouponStockCache 按需加载，这里只保证库里有数据。
 */
@Component
public class CouponDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CouponDataSeeder.class);

    private final CouponTemplateRepository repository;
    private final CouponStockCache stockCache;

    public CouponDataSeeder(CouponTemplateRepository repository, CouponStockCache stockCache) {
        this.repository = repository;
        this.stockCache = stockCache;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        List<CouponTemplate> templates = repository.saveAll(List.of(
                cash("新人无门槛 20 元券", "0", "20", 500),
                cash("满 500 减 80", "500", "80", 300),
                cash("满 1000 减 200", "1000", "200", 200),
                discount("全场 9 折券", "0", "0.90", 400)));
        templates.forEach(template -> stockCache.reset(template.getId(), template.getStock()));
        log.info("已初始化 {} 张优惠券模板", templates.size());
    }

    private CouponTemplate cash(String title, String threshold, String discount, int total) {
        return template(title, CouponTemplate.TYPE_CASH, threshold, discount, total);
    }

    private CouponTemplate discount(String title, String threshold, String rate, int total) {
        return template(title, CouponTemplate.TYPE_DISCOUNT, threshold, rate, total);
    }

    private CouponTemplate template(String title, String type, String threshold, String discount, int total) {
        CouponTemplate template = new CouponTemplate();
        template.setTitle(title);
        template.setType(type);
        template.setThreshold(new BigDecimal(threshold));
        template.setDiscount(new BigDecimal(discount));
        template.setTotal(total);
        template.setStock(total);
        template.setBeginTime(LocalDateTime.now().minusDays(1));
        template.setEndTime(LocalDateTime.now().plusDays(30));
        template.setStatus(CouponTemplate.STATUS_ON);
        return template;
    }
}