package com.zhixing.learning.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Redis 版进度缓存：Hash 存最新进度，ZSet 存到期时间，后台线程按到期时间弹出合并落库。
 * <p>
 * 多实例部署时任意实例都能读到某用户的最新进度，实例重启也不丢窗口内的上报；
 * 弹出与删除在同一个 Lua 脚本内完成，避免多个实例重复处理同一条。
 */
@Component
@Profile("docker")
public class RedisProgressCache implements ProgressCache {

    private static final Logger log = LoggerFactory.getLogger(RedisProgressCache.class);

    private static final String PENDING_HASH = "zx:learning:progress:pending";
    private static final String PENDING_DUE = "zx:learning:progress:due";

    private static final RedisScript<String> POP_DUE_SCRIPT = new DefaultRedisScript<>("""
            local members = redis.call('ZRANGEBYSCORE', KEYS[2], '-inf', ARGV[1], 'LIMIT', 0, 1)
            if #members == 0 then
              return nil
            end
            local member = members[1]
            local value = redis.call('HGET', KEYS[1], member)
            redis.call('ZREM', KEYS[2], member)
            redis.call('HDEL', KEYS[1], member)
            return value
            """, String.class);

    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;
    private final ProgressWriter progressWriter;
    private final long flushDelayMillis;
    private final ExecutorService flusher = Executors.newSingleThreadExecutor(runnable -> {
        Thread thread = new Thread(runnable, "progress-flusher");
        thread.setDaemon(true);
        return thread;
    });
    private final AtomicBoolean running = new AtomicBoolean(true);

    public RedisProgressCache(StringRedisTemplate redis, ObjectMapper objectMapper,
                              ProgressWriter progressWriter,
                              @Value("${zx.learning.flush-delay-ms:2000}") long flushDelayMillis) {
        this.redis = redis;
        this.objectMapper = objectMapper;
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
        String member = member(point.userId(), point.lessonId());
        try {
            redis.opsForHash().put(PENDING_HASH, member, objectMapper.writeValueAsString(point));
            redis.opsForZSet().add(PENDING_DUE, member, System.currentTimeMillis() + flushDelayMillis);
        } catch (com.fasterxml.jackson.core.JsonProcessingException ex) {
            throw new IllegalStateException("进度写入缓存失败", ex);
        }
    }

    @Override
    public ProgressPoint get(long userId, long lessonId) {
        Object value = redis.opsForHash().get(PENDING_HASH, member(userId, lessonId));
        return value == null ? null : parse(String.valueOf(value));
    }

    @Override
    public List<ProgressPoint> pendingOf(long userId) {
        List<ProgressPoint> result = new ArrayList<>();
        for (Map.Entry<Object, Object> entry : redis.opsForHash().entries(PENDING_HASH).entrySet()) {
            if (!String.valueOf(entry.getKey()).startsWith(userId + ":")) {
                continue;
            }
            ProgressPoint point = parse(String.valueOf(entry.getValue()));
            if (point != null) {
                result.add(point);
            }
        }
        return result;
    }

    @Override
    public int pendingCount() {
        Long size = redis.opsForZSet().zCard(PENDING_DUE);
        return size == null ? 0 : size.intValue();
    }

    @Override
    public void flushAll() {
        for (Map.Entry<Object, Object> entry : redis.opsForHash().entries(PENDING_HASH).entrySet()) {
            String member = String.valueOf(entry.getKey());
            redis.opsForZSet().remove(PENDING_DUE, member);
            redis.opsForHash().delete(PENDING_HASH, member);
            flushValue(member, String.valueOf(entry.getValue()));
        }
    }

    private void loop() {
        while (running.get()) {
            try {
                String value = redis.execute(POP_DUE_SCRIPT, List.of(PENDING_HASH, PENDING_DUE),
                        String.valueOf(System.currentTimeMillis()));
                if (value == null) {
                    Thread.sleep(200);
                    continue;
                }
                flushValue(null, value);
            } catch (InterruptedException ex) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception ex) {
                log.warn("进度落库异常: {}", ex.getMessage());
                sleepQuietly();
            }
        }
    }

    /** 落库失败放回队列（延迟 2s 重试），进度是可重报数据，不必为此拖垮心跳接口。 */
    private void flushValue(String member, String json) {
        ProgressPoint point = parse(json);
        if (point == null) {
            return;
        }
        try {
            progressWriter.flush(point);
        } catch (Exception ex) {
            log.warn("进度落库失败，稍后重试 user={} lesson={}: {}",
                    point.userId(), point.lessonId(), ex.getMessage());
            String retryMember = member == null ? member(point.userId(), point.lessonId()) : member;
            redis.opsForHash().put(PENDING_HASH, retryMember, json);
            redis.opsForZSet().add(PENDING_DUE, retryMember, System.currentTimeMillis() + flushDelayMillis);
        }
    }

    private ProgressPoint parse(String json) {
        try {
            return objectMapper.readValue(json, ProgressPoint.class);
        } catch (Exception ex) {
            log.warn("进度反序列化失败，已忽略: {}", ex.getMessage());
            return null;
        }
    }

    private static void sleepQuietly() {
        try {
            Thread.sleep(200);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    private static String member(long userId, long lessonId) {
        return userId + ":" + lessonId;
    }
}