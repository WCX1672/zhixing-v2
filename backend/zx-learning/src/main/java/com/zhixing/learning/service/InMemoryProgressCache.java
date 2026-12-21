package com.zhixing.learning.service;

import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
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
 * 进程内进度缓存：写内存 + DelayQueue 延迟合并落库（本地默认实现）。
 * <p>
 * 单机可用，重启会丢失尚未落库的窗口（默认 2s），这是有意为之的取舍：
 * 进度是「可重报」数据，宁可少写一次，也不要为了强一致把心跳变成同步写库。
 */
@Component
@Profile("!docker")
public class InMemoryProgressCache implements ProgressCache {

    private static final Logger log = LoggerFactory.getLogger(InMemoryProgressCache.class);

    private final ProgressWriter progressWriter;
    private final long flushDelayMillis;
    private final Map<String, ProgressPoint> pending = new ConcurrentHashMap<>();
    private final DelayQueue<FlushTask> dirty = new DelayQueue<>();
    private final ExecutorService flusher = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "progress-flusher");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean running = new AtomicBoolean(true);

    public InMemoryProgressCache(ProgressWriter progressWriter,
                                 @Value("${zx.learning.flush-delay-ms:2000}") long flushDelayMillis) {
        this.progressWriter = progressWriter;
        this.flushDelayMillis = Math.max(flushDelayMillis, 0);
    }

    @PostConstruct
    void start() {
        flusher.execute(this::loop);
    }

    @PreDestroy
    void stop() {
        running.set(false);
        flusher.shutdownNow();
        flushAll();
    }

    @Override
    public void update(ProgressPoint point) {
        pending.put(key(point.userId(), point.lessonId()), point);
        dirty.offer(new FlushTask(point.userId(), point.lessonId(), flushDelayMillis));
    }

    @Override
    public ProgressPoint get(long userId, long lessonId) {
        return pending.get(key(userId, lessonId));
    }

    @Override
    public List<ProgressPoint> pendingOf(long userId) {
        List<ProgressPoint> result = new ArrayList<>();
        for (ProgressPoint point : pending.values()) {
            if (point.userId() == userId) {
                result.add(point);
            }
        }
        return result;
    }

    @Override
    public int pendingCount() {
        return pending.size();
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
                FlushTask task = dirty.take();
                flush(key(task.userId, task.lessonId));
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                log.warn("进度落库失败，将在下次上报时重试: {}", ex.getMessage());
            }
        }
    }

    private void flush(String key) {
        ProgressPoint point = pending.remove(key);
        if (point == null) {
            return;
        }
        progressWriter.flush(point);
    }

    private static String key(long userId, long lessonId) {
        return userId + ":" + lessonId;
    }

    /** DelayQueue 元素：同一个课时反复上报时只保留最后一次。 */
    private static final class FlushTask implements Delayed {

        private final long userId;
        private final long lessonId;
        private final long deadline;

        private FlushTask(long userId, long lessonId, long delayMillis) {
            this.userId = userId;
            this.lessonId = lessonId;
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