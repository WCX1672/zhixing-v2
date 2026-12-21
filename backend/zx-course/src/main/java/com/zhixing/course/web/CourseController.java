package com.zhixing.course.web;

import com.zhixing.common.security.AdminGuard;
import com.zhixing.common.web.PageResult;
import com.zhixing.common.web.Result;
import com.zhixing.course.service.CourseService;
import com.zhixing.course.web.dto.AdminCourseRequest;
import com.zhixing.course.web.dto.CourseVO;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/courses")
public class CourseController {

    private final CourseService courseService;

    public CourseController(CourseService courseService) {
        this.courseService = courseService;
    }

    @GetMapping
    public Result<PageResult<CourseVO>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String keyword) {
        return Result.ok(courseService.page(page, size, keyword));
    }

    @GetMapping("/{id}")
    public Result<CourseVO> detail(@PathVariable long id) {
        return Result.ok(courseService.detail(id));
    }

    // ---------- 管理端（服务侧二次鉴权，不依赖 BFF） ----------

    @GetMapping("/admin/all")
    public Result<List<CourseVO>> adminList() {
        AdminGuard.requireAdmin();
        return Result.ok(courseService.adminList());
    }

    @PostMapping("/admin")
    public Result<CourseVO> create(@RequestBody AdminCourseRequest request) {
        AdminGuard.requireAdmin();
        return Result.ok(courseService.create(request));
    }

    @PutMapping("/admin/{id}")
    public Result<CourseVO> update(@PathVariable long id, @RequestBody AdminCourseRequest request) {
        AdminGuard.requireAdmin();
        return Result.ok(courseService.update(id, request));
    }

    @PostMapping("/admin/{id}/status")
    public Result<CourseVO> changeStatus(@PathVariable long id, @RequestParam String status) {
        AdminGuard.requireAdmin();
        return Result.ok(courseService.changeStatus(id, status));
    }
}