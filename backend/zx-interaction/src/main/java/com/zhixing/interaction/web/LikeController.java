package com.zhixing.interaction.web;

import com.zhixing.common.security.UserContext;
import com.zhixing.common.web.Result;
import com.zhixing.interaction.service.LikeService;
import com.zhixing.interaction.web.dto.LikeRequest;
import com.zhixing.interaction.web.dto.LikeVO;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 网关路由：/it/** → 本服务（StripPrefix 后为 /likes/**）。
 */
@RestController
public class LikeController {

    private final LikeService likeService;

    public LikeController(LikeService likeService) {
        this.likeService = likeService;
    }

    @PostMapping("/likes")
    public Result<LikeVO> like(@RequestBody LikeRequest request) {
        return Result.ok(likeService.like(UserContext.userId(), request.targetType(), request.targetId()));
    }

    @DeleteMapping("/likes")
    public Result<LikeVO> unlike(@RequestParam String targetType, @RequestParam long targetId) {
        return Result.ok(likeService.unlike(UserContext.userId(), targetType, targetId));
    }

    @GetMapping("/likes/{targetType}/{targetId}")
    public Result<LikeVO> status(@PathVariable String targetType, @PathVariable long targetId) {
        return Result.ok(likeService.status(UserContext.userId(), targetType, targetId));
    }
}