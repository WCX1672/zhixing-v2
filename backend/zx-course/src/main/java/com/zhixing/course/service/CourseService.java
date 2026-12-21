package com.zhixing.course.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.common.web.PageResult;
import com.zhixing.course.domain.Course;
import com.zhixing.course.repo.CourseRepository;
import com.zhixing.course.web.dto.AdminCourseRequest;
import com.zhixing.course.web.dto.CourseVO;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.List;

@Service
public class CourseService {

    private static final int MAX_PAGE_SIZE = 50;
    private static final String ON = "ON";
    private static final String OFF = "OFF";

    private final CourseRepository repository;

    public CourseService(CourseRepository repository) {
        this.repository = repository;
    }

    /** 学员视角：只看上架课程。 */
    public PageResult<CourseVO> page(int page, int size, String keyword) {
        int pageIndex = Math.max(page - 1, 0);
        int pageSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(pageIndex, pageSize, Sort.by("id"));
        Page<Course> result = (keyword == null || keyword.isBlank())
                ? repository.findByStatus(ON, pageable)
                : repository.findByStatusAndNameContaining(ON, keyword.trim(), pageable);
        List<CourseVO> list = result.getContent().stream().map(CourseService::toVO).toList();
        return PageResult.of(list, result.getTotalElements(), pageIndex + 1, pageSize);
    }

    public CourseVO detail(long id) {
        Course course = repository.findById(id)
                .orElseThrow(() -> BizException.notFound("课程不存在"));
        if (OFF.equals(course.getStatus())) {
            throw BizException.notFound("课程已下架");
        }
        return toVO(course);
    }

    /** 管理端：全部课程（含下架）。 */
    public List<CourseVO> adminList() {
        return repository.findAll(Sort.by("id")).stream().map(CourseService::toVO).toList();
    }

    public CourseVO create(AdminCourseRequest request) {
        Course course = new Course();
        apply(course, request, true);
        return toVO(repository.save(course));
    }

    public CourseVO update(long id, AdminCourseRequest request) {
        Course course = repository.findById(id)
                .orElseThrow(() -> BizException.notFound("课程不存在"));
        apply(course, request, false);
        return toVO(repository.save(course));
    }

    /** 上架/下架。下架后学员列表与详情都不再返回该课程。 */
    public CourseVO changeStatus(long id, String status) {
        String normalized = status == null ? "" : status.trim().toUpperCase();
        if (!ON.equals(normalized) && !OFF.equals(normalized)) {
            throw BizException.badRequest("课程状态只支持 ON / OFF");
        }
        Course course = repository.findById(id)
                .orElseThrow(() -> BizException.notFound("课程不存在"));
        course.setStatus(normalized);
        return toVO(repository.save(course));
    }

    private static void apply(Course course, AdminCourseRequest request, boolean creating) {
        if (request == null) {
            throw BizException.badRequest("课程信息不能为空");
        }
        if (creating || request.name() != null) {
            if (request.name() == null || request.name().isBlank()) {
                throw BizException.badRequest("课程名称不能为空");
            }
            course.setName(request.name().trim());
        }
        if (request.summary() != null) {
            course.setSummary(request.summary());
        }
        if (request.price() != null) {
            if (request.price().signum() < 0) {
                throw BizException.badRequest("课程价格不能为负");
            }
            course.setPrice(request.price());
        } else if (creating) {
            throw BizException.badRequest("课程价格不能为空");
        }
        if (request.lessonCount() != null) {
            course.setLessonCount(Math.max(request.lessonCount(), 0));
        }
        if (request.level() != null && !request.level().isBlank()) {
            course.setLevel(request.level().trim().toUpperCase());
        } else if (creating) {
            course.setLevel("BEGINNER");
        }
        if (request.status() != null && !request.status().isBlank()) {
            String status = request.status().trim().toUpperCase();
            if (!ON.equals(status) && !OFF.equals(status)) {
                throw BizException.badRequest("课程状态只支持 ON / OFF");
            }
            course.setStatus(status);
        }
        if (creating && course.getPrice() == null) {
            course.setPrice(BigDecimal.ZERO);
        }
    }

    private static CourseVO toVO(Course course) {
        return new CourseVO(course.getId(), course.getName(), course.getSummary(),
                course.getPrice(), course.getLessonCount(), course.getLevel(), course.getStatus());
    }
}