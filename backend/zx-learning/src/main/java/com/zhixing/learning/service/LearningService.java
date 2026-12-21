package com.zhixing.learning.service;

import com.zhixing.common.exception.BizException;
import com.zhixing.learning.domain.EnrolledCourse;
import com.zhixing.learning.domain.LearningRecord;
import com.zhixing.learning.domain.Lesson;
import com.zhixing.learning.repo.EnrolledCourseRepository;
import com.zhixing.learning.repo.LearningRecordRepository;
import com.zhixing.learning.repo.LessonRepository;
import com.zhixing.learning.mq.LessonFinishedPublisher;
import com.zhixing.mq.event.LessonFinishedEvent;
import com.zhixing.learning.web.dto.CourseProgressVO;
import com.zhixing.learning.web.dto.EnrollRequest;
import com.zhixing.learning.web.dto.LessonProgressVO;
import com.zhixing.learning.web.dto.LessonVO;
import com.zhixing.learning.web.dto.LearningSummaryVO;
import com.zhixing.learning.web.dto.MyProgressVO;
import com.zhixing.learning.web.dto.ReportProgressRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
public class LearningService {

    private static final Logger log = LoggerFactory.getLogger(LearningService.class);

    private final LessonRepository lessonRepository;
    private final EnrolledCourseRepository enrolledRepository;
    private final LearningRecordRepository recordRepository;
    private final ProgressCache progressCache;
    private final LessonFinishedPublisher lessonFinishedPublisher;

    public LearningService(LessonRepository lessonRepository,
                           EnrolledCourseRepository enrolledRepository,
                           LearningRecordRepository recordRepository,
                           ProgressCache progressCache,
                           LessonFinishedPublisher lessonFinishedPublisher) {
        this.lessonRepository = lessonRepository;
        this.enrolledRepository = enrolledRepository;
        this.recordRepository = recordRepository;
        this.progressCache = progressCache;
        this.lessonFinishedPublisher = lessonFinishedPublisher;
    }

    public List<LessonVO> lessons(long courseId) {
        return lessonRepository.findByCourseIdOrderBySeqAsc(courseId).stream()
                .map(lesson -> new LessonVO(lesson.getId(), lesson.getCourseId(), lesson.getName(),
                        lesson.getSeq(), lesson.getDurationSeconds()))
                .toList();
    }

    /** 上报进度：只写缓存，由 ProgressCache 异步合并落库。 */
    public void report(long userId, ReportProgressRequest request) {
        if (request.lessonId() <= 0) {
            throw BizException.badRequest("课时 ID 不能为空");
        }
        Lesson lesson = lessonRepository.findById(request.lessonId())
                .orElseThrow(() -> BizException.notFound("课时不存在"));
        if (lesson.getCourseId() != request.courseId()) {
            throw BizException.badRequest("课时不属于该课程");
        }
        ensureEnrolled(userId, lesson.getCourseId(), "课程 " + lesson.getCourseId());
        progressCache.update(new ProgressPoint(userId, request.courseId(), request.lessonId(),
                Math.max(request.seconds(), 0), request.finished(), LocalDateTime.now()));
        if (request.finished()) {
            // 幂等交给互动域（业务单号 LESSON:{id}），重复投递/重复调用都没有副作用
            lessonFinishedPublisher.lessonFinished(new LessonFinishedEvent(
                    userId, lesson.getId(), lesson.getName()));
        }
    }

    @Transactional
    public void enroll(long userId, EnrollRequest request) {
        if (request.courseId() <= 0) {
            throw BizException.badRequest("课程 ID 不能为空");
        }
        String name = (request.courseName() == null || request.courseName().isBlank())
                ? "课程 " + request.courseId()
                : request.courseName().trim();
        Optional<EnrolledCourse> existing = enrolledRepository.findByUserIdAndCourseId(userId, request.courseId());
        if (existing.isPresent()) {
            return;
        }
        EnrolledCourse enrolled = new EnrolledCourse();
        enrolled.setUserId(userId);
        enrolled.setCourseId(request.courseId());
        enrolled.setCourseName(name);
        enrolledRepository.save(enrolled);
        log.info("用户 {} 已加入课程 {}({})", userId, request.courseId(), name);
    }

    public MyProgressVO myProgress(long userId) {
        Map<Long, ProgressPoint> merged = mergeRecords(userId);
        Map<Long, Lesson> lessons = new HashMap<>();
        lessonRepository.findAll().forEach(lesson -> lessons.put(lesson.getId(), lesson));

        List<CourseProgressVO> courses = new ArrayList<>();
        for (EnrolledCourse enrolled : enrolledRepository.findByUserId(userId)) {
            List<Lesson> courseLessons = lessonRepository.findByCourseIdOrderBySeqAsc(enrolled.getCourseId());
            int learned = 0;
            ProgressPoint last = null;
            for (Lesson lesson : courseLessons) {
                ProgressPoint point = merged.get(lesson.getId());
                if (point != null && (point.progressSeconds() > 0 || point.finished())) {
                    learned++;
                    if (last == null || point.updateTime().isAfter(last.updateTime())) {
                        last = point;
                    }
                }
            }
            int total = courseLessons.size();
            int percent = total == 0 ? 0 : Math.min(100, learned * 100 / total);
            String lastLessonName = last == null ? null : nameOf(lessons.get(last.lessonId()));
            LocalDateTime updateTime = last == null ? enrolled.getCreateTime() : last.updateTime();
            courses.add(new CourseProgressVO(enrolled.getCourseId(), enrolled.getCourseName(),
                    total, learned, percent, lastLessonName, updateTime));
        }
        courses.sort(Comparator.comparing(CourseProgressVO::updateTime).reversed());
        int totalLessons = courses.stream().mapToInt(CourseProgressVO::totalLessons).sum();
        int learnedLessons = courses.stream().mapToInt(CourseProgressVO::learnedLessons).sum();
        return new MyProgressVO(courses, totalLessons, learnedLessons);
    }

    /** 先把缓存里的最新进度落库，供前端刷新时读到一致结果。 */
    public void flush() {
        progressCache.flushAll();
    }

    /** 某门课程下每节课的进度（含未落库部分）。 */
    public List<LessonProgressVO> courseProgress(long userId, long courseId) {
        Map<Long, ProgressPoint> merged = mergeRecords(userId);
        List<LessonProgressVO> result = new ArrayList<>();
        for (Lesson lesson : lessonRepository.findByCourseIdOrderBySeqAsc(courseId)) {
            ProgressPoint point = merged.get(lesson.getId());
            if (point == null) {
                result.add(new LessonProgressVO(lesson.getId(), 0, false));
            } else {
                result.add(new LessonProgressVO(lesson.getId(), point.progressSeconds(), point.finished()));
            }
        }
        return result;
    }

    public int pendingCount() {
        return progressCache.pendingCount();
    }

    /** 管理端概览：报名数、进度记录数、已学完课时数。 */
    public LearningSummaryVO adminSummary() {
        return new LearningSummaryVO(enrolledRepository.count(), recordRepository.count(),
                recordRepository.countByFinished(true));
    }

    private Map<Long, ProgressPoint> mergeRecords(long userId) {
        Map<Long, ProgressPoint> merged = new LinkedHashMap<>();
        for (LearningRecord record : recordRepository.findByUserId(userId)) {
            merged.put(record.getLessonId(), new ProgressPoint(record.getUserId(), record.getCourseId(),
                    record.getLessonId(), record.getProgressSeconds(), record.isFinished(), record.getUpdateTime()));
        }
        for (ProgressPoint point : progressCache.pendingOf(userId)) {
            ProgressPoint existing = merged.get(point.lessonId());
            if (existing == null || point.updateTime().isAfter(existing.updateTime())) {
                merged.put(point.lessonId(), point);
            }
        }
        return merged;
    }

    private void ensureEnrolled(long userId, long courseId, String courseName) {
        if (enrolledRepository.findByUserIdAndCourseId(userId, courseId).isPresent()) {
            return;
        }
        EnrolledCourse enrolled = new EnrolledCourse();
        enrolled.setUserId(userId);
        enrolled.setCourseId(courseId);
        enrolled.setCourseName(courseName);
        enrolledRepository.save(enrolled);
    }

    private static String nameOf(Lesson lesson) {
        return lesson == null ? null : lesson.getName();
    }
}