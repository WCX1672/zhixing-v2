package com.zhixing.interaction.service;

import com.zhixing.interaction.domain.PointsRecord;
import com.zhixing.interaction.domain.UserPoints;
import com.zhixing.interaction.repo.PointsRecordRepository;
import com.zhixing.interaction.repo.UserPointsRepository;
import com.zhixing.interaction.web.dto.GrantPointsRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

/**
 * 积分账户与流水的事务边界。
 * <p>
 * 先写流水（唯一约束在此触发，重复请求直接回滚），再改账户余额，
 * 保证「余额」和「流水」永远一致，不会出现加了积分却没流水的脏账。
 */
@Component
public class PointsWriter {

    private final UserPointsRepository pointsRepository;
    private final PointsRecordRepository recordRepository;

    public PointsWriter(UserPointsRepository pointsRepository, PointsRecordRepository recordRepository) {
        this.pointsRepository = pointsRepository;
        this.recordRepository = recordRepository;
    }

    @Transactional
    public int apply(long userId, String nickname, GrantPointsRequest request) {
        UserPoints account = pointsRepository.findByUserId(userId).orElseGet(() -> newAccount(userId, nickname));
        if (account.getNickname() == null && nickname != null) {
            account.setNickname(nickname);
        }
        int balanceAfter = account.getBalance() + request.points();

        PointsRecord record = new PointsRecord();
        record.setUserId(userId);
        record.setBizNo(request.bizNo());
        record.setReason(request.reason());
        record.setChange(request.points());
        record.setBalanceAfter(balanceAfter);
        // saveAndFlush：让唯一约束立刻生效，重复单号在事务内就被拦下
        recordRepository.saveAndFlush(record);

        account.setBalance(balanceAfter);
        account.setTotal(account.getTotal() + Math.max(request.points(), 0));
        account.setUpdateTime(LocalDateTime.now());
        pointsRepository.save(account);
        return balanceAfter;
    }

    private static UserPoints newAccount(long userId, String nickname) {
        UserPoints account = new UserPoints();
        account.setUserId(userId);
        account.setNickname(nickname);
        account.setBalance(0);
        account.setTotal(0);
        return account;
    }
}