package com.zhixing.learning.web;

import com.zhixing.common.security.AdminGuard;
import com.zhixing.common.security.UserContext;
import com.zhixing.common.web.Result;
import com.zhixing.learning.service.LearningService;
import com.zhixing.learning.web.dto.EnrollRequest;
import com.zhixing.learning.web.dto.LearningSummaryVO;
import com.zhixing.learning.web.dto.LessonProgressVO;
import com.zhixing.learning.web.dto.LessonVO;
import com.zhixing.learning.web.dto.MyProgressVO;
import com.zhixing.learning.web.dto.ReportProgressRequest;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * 网关路由：/ls/** → 本服务（StripPrefix 后为 /courses、/progress、/enroll）。
 */
@RestController
public class LearningController {

    private final LearningService learningService;

    public LearningController(LearningService learningService) {
        this.learningService = learningService;
    }

    @GetMapping("/courses/{courseId}/lessons")
    public Result<List<LessonVO>> lessons(@PathVariable long courseId) {
        return Result.ok(learningService.lessons(courseId));
    }

    @GetMapping("/progress/my")
    public Result<MyProgressVO> myProgress() {
        return Result.ok(learningService.myProgress(UserContext.userId()));
    }

    @GetMapping("/progress/course/{courseId}")
    public Result<List<LessonProgressVO>> courseProgress(@PathVariable long courseId) {
        return Result.ok(learningService.courseProgress(UserContext.userId(), courseId));
    }

    @PostMapping("/progress/report")
    public Result<Void> report(@RequestBody ReportProgressRequest request) {
        learningService.report(UserContext.userId(), request);
        return Result.ok();
    }

    /** 下单成功后由交易域调用，把课程加入我的学习。 */
    @PostMapping("/enroll")
    public Result<Void> enroll(@RequestBody EnrollRequest request) {
        learningService.enroll(UserContext.userId(), request);
        return Result.ok();
    }

    /** 演示用：立即把缓存进度落库。 */
    @PostMapping("/progress/flush")
    public Result<Integer> flush() {
        int pending = learningService.pendingCount();
        learningService.flush();
        return Result.ok(pending);
    }

    // ---------- 管理端 ----------

    @GetMapping("/progress/admin/summary")
    public Result<LearningSummaryVO> adminSummary() {
        AdminGuard.requireAdmin();
        return Result.ok(learningService.adminSummary());
    }
}