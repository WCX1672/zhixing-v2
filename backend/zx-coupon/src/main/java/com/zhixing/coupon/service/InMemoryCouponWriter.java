package com.zhixing.coupon.service;

import com.zhixing.coupon.domain.UserCoupon;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.DelayQueue;
import java.util.concurrent.Delayed;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * 单线程 + DelayQueue 的异步落库器。
 * <p>
 * 领取时已经原子扣过库存，这里只负责持久化；写失败（含并发重复领取触发唯一约束）就回补库存，
 * 让「缓存库存」与「数据库库存」重新对齐，不会出现领了却没发券的悬空记录。
 */
@Component
@Profile("!docker")
public class InMemoryCouponWriter implements CouponWriter {

    private static final Logger log = LoggerFactory.getLogger(InMemoryCouponWriter.class);

    private final CouponReceivePersister persister;
    private final CouponStockCache stockCache;
    private final long flushDelayMillis;
    private final Map<String, UserCoupon> pending = new ConcurrentHashMap<>();
    private final DelayQueue<WriteTask> queue = new DelayQueue<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "coupon-writer");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean running = new AtomicBoolean(true);

    public InMemoryCouponWriter(CouponReceivePersister persister,
                                CouponStockCache stockCache,
                                @Value("${zx.coupon.flush-delay-ms:300}") long flushDelayMillis) {
        this.persister = persister;
        this.stockCache = stockCache;
        this.flushDelayMillis = Math.max(flushDelayMillis, 0);
    }

    @PostConstruct
    void start() {
        worker.execute(this::loop);
    }

    @PreDestroy
    void stop() {
        running.set(false);
        worker.shutdownNow();
        flushAll();
    }

    @Override
    public void submit(UserCoupon coupon) {
        pending.put(key(coupon.getUserId(), coupon.getTemplateId()), coupon);
        queue.offer(new WriteTask(coupon.getUserId(), coupon.getTemplateId(), flushDelayMillis));
    }

    @Override
    public List<UserCoupon> pendingOf(long userId) {
        List<UserCoupon> result = new ArrayList<>();
        for (UserCoupon coupon : pending.values()) {
            if (coupon.getUserId() == userId) {
                result.add(coupon);
            }
        }
        return result;
    }

    @Override
    public int pendingCount() {
        return pending.size();
    }

    @Override
    public void flushUser(long userId) {
        for (Map.Entry<String, UserCoupon> entry : pending.entrySet()) {
            if (entry.getValue().getUserId() == userId) {
                flush(entry.getKey());
            }
        }
    }

    @Override
    public void flushAll() {
        for (String key : new ArrayList<>(pending.keySet())) {
            flush(key);
        }
    }

    private void loop() {
        while (running.get()) {
            try {
                WriteTask task = queue.take();
                flush(key(task.userId, task.templateId));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                log.warn("领券落库异常: {}", ex.getMessage());
            }
        }
    }

    private void flush(String key) {
        UserCoupon coupon = pending.remove(key);
        if (coupon == null) {
            return;
        }
        try {
            persister.persist(coupon);
        } catch (DataIntegrityViolationException ex) {
            log.info("重复领取，忽略并回补库存 template={} user={}", coupon.getTemplateId(), coupon.getUserId());
            stockCache.restore(coupon.getTemplateId());
        } catch (Exception ex) {
            log.warn("领券落库失败，回补库存 template={} user={}: {}",
                    coupon.getTemplateId(), coupon.getUserId(), ex.getMessage());
            stockCache.restore(coupon.getTemplateId());
        }
    }

    private static String key(long userId, long templateId) {
        return userId + ":" + templateId;
    }

    /** DelayQueue 元素：同一用户同一模板只保留最后一次写入。 */
    private static final class WriteTask implements Delayed {

        private final long userId;
        private final long templateId;
        private final long deadline;

        private WriteTask(long userId, long templateId, long delayMillis) {
            this.userId = userId;
            this.templateId = templateId;
            this.deadline = System.currentTimeMillis() + delayMillis;
        }

        @Override
        public long getDelay(TimeUnit unit) {
            return unit.convert(deadline - System.currentTimeMillis(), TimeUnit.MILLISECONDS);
        }

        @Override
        public int compareTo(Delayed other) {
            return Long.compare(getDelay(TimeUnit.MILLISECONDS), other.getDelay(TimeUnit.MILLISECONDS));
        }
    }
}