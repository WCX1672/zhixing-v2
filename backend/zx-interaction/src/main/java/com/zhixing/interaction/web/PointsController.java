package com.zhixing.interaction.web;

import com.zhixing.common.security.UserContext;
import com.zhixing.common.web.Result;
import com.zhixing.interaction.service.PointsService;
import com.zhixing.interaction.web.dto.GrantPointsRequest;
import com.zhixing.interaction.web.dto.PointAccountVO;
import com.zhixing.interaction.web.dto.PointsRecordVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
public class PointsController {

    private final PointsService pointsService;

    public PointsController(PointsService pointsService) {
        this.pointsService = pointsService;
    }

    @GetMapping("/points/my")
    public Result<PointAccountVO> my() {
        return Result.ok(pointsService.my(UserContext.userId()));
    }

    @GetMapping("/points/records")
    public Result<List<PointsRecordVO>> records(@RequestParam(defaultValue = "20") int size) {
        return Result.ok(pointsService.records(UserContext.userId(), size));
    }

    /** 内部接口：学习域学完一节、交易域支付成功后调用，按 bizNo 幂等。 */
    @PostMapping("/points/grant")
    public Result<PointAccountVO> grant(@RequestBody GrantPointsRequest request) {
        var principal = UserContext.require();
        return Result.ok(pointsService.grant(principal.userId(), principal.name(), request));
    }
}