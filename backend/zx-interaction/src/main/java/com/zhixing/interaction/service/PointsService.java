package com.zhixing.interaction.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.interaction.domain.UserPoints;
import com.zhixing.interaction.repo.PointsRecordRepository;
import com.zhixing.interaction.repo.UserPointsRepository;
import com.zhixing.interaction.web.dto.GrantPointsRequest;
import com.zhixing.interaction.web.dto.PointAccountVO;
import com.zhixing.interaction.web.dto.PointsRecordVO;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

import java.util.List;

/**
 * 积分服务。发放用业务单号做幂等：同一单号重复调用直接返回当前账户，不会重复加分。
 */
@Service
public class PointsService {

    private static final Logger log = LoggerFactory.getLogger(PointsService.class);

    private final UserPointsRepository pointsRepository;
    private final PointsRecordRepository recordRepository;
    private final PointsWriter writer;
    private final ApplicationEventPublisher eventPublisher;

    public PointsService(UserPointsRepository pointsRepository, PointsRecordRepository recordRepository,
                         PointsWriter writer, ApplicationEventPublisher eventPublisher) {
        this.pointsRepository = pointsRepository;
        this.recordRepository = recordRepository;
        this.writer = writer;
        this.eventPublisher = eventPublisher;
    }

    public PointAccountVO my(long userId) {
        return pointsRepository.findByUserId(userId)
                .map(PointsService::toVO)
                .orElseGet(() -> new PointAccountVO(userId, null, 0, 0));
    }

    /**
     * 发放积分。bizNo 已存在视为幂等成功，返回当前账户。
     */
    public PointAccountVO grant(long userId, String nickname, GrantPointsRequest request) {
        if (request == null || request.bizNo() == null || request.bizNo().isBlank()) {
            throw BizException.badRequest("业务单号不能为空");
        }
        if (request.points() == 0 || request.points() < -10_000 || request.points() > 10_000) {
            throw BizException.badRequest("积分变动不合法");
        }
        String reason = (request.reason() == null || request.reason().isBlank()) ? "系统发放" : request.reason().trim();
        if (recordRepository.existsByUserIdAndBizNo(userId, request.bizNo())) {
            log.info("积分重复发放，按幂等处理 user={} biz={}", userId, request.bizNo());
            return my(userId);
        }
        boolean applied = false;
        try {
            writer.apply(userId, nickname, new GrantPointsRequest(request.bizNo(), reason, request.points()));
            applied = true;
        } catch (DataIntegrityViolationException duplicate) {
            // 并发下唯一约束兜底：同样按幂等成功处理
            log.info("积分并发重复，唯一约束拦截 user={} biz={}", userId, request.bizNo());
        }
        if (applied) {
            // 事务已提交，排行榜实现据此做增量更新（Redis ZSet）
            eventPublisher.publishEvent(new PointsGrantedEvent(userId, request.points()));
        }
        return my(userId);
    }

    public List<PointsRecordVO> records(long userId, int size) {
        int limit = Math.min(Math.max(size, 1), 100);
        return recordRepository.findByUserIdOrderByIdDesc(userId).stream()
                .limit(limit)
                .map(record -> new PointsRecordVO(record.getId(), record.getBizNo(), record.getReason(),
                        record.getChange(), record.getBalanceAfter(), record.getCreateTime()))
                .toList();
    }

    private static PointAccountVO toVO(UserPoints account) {
        return new PointAccountVO(account.getUserId(), account.getNickname(), account.getBalance(),
                account.getTotal());
    }
}