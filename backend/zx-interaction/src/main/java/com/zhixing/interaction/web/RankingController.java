package com.zhixing.interaction.web;

import com.zhixing.common.web.Result;
import com.zhixing.interaction.service.RankingQuery;
import com.zhixing.interaction.web.dto.RankingVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class RankingController {

    private final RankingQuery rankingService;

    public RankingController(RankingQuery rankingService) {
        this.rankingService = rankingService;
    }

    @GetMapping("/rankings")
    public Result<RankingVO> ranking(@RequestParam(defaultValue = "WEEK") String period,
                                     @RequestParam(defaultValue = "10") int size) {
        return Result.ok(rankingService.ranking(period, size));
    }
}