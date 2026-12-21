package com.zhixing.learning.bootstrap;

import com.zhixing.learning.domain.EnrolledCourse;
import com.zhixing.learning.domain.LearningRecord;
import com.zhixing.learning.domain.Lesson;
import com.zhixing.learning.repo.EnrolledCourseRepository;
import com.zhixing.learning.repo.LearningRecordRepository;
import com.zhixing.learning.repo.LessonRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

/**
 * 本地演示数据：课表 + 一个学员的两门课程进度。
 * 生产环境的课表由课程域同步，这里只是为了让零依赖启动后能看到完整页面。
 */
@Component
public class LearningDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(LearningDataSeeder.class);
    private static final long DEMO_USER_ID = 1L;

    private static final String[] CHAPTERS = {"课程导学", "环境准备", "核心知识点精讲", "综合实战"};
    private static final int[] DURATIONS = {600, 900, 1200, 1500};

    private final LessonRepository lessonRepository;
    private final EnrolledCourseRepository enrolledRepository;
    private final LearningRecordRepository recordRepository;

    public LearningDataSeeder(LessonRepository lessonRepository,
                              EnrolledCourseRepository enrolledRepository,
                              LearningRecordRepository recordRepository) {
        this.lessonRepository = lessonRepository;
        this.enrolledRepository = enrolledRepository;
        this.recordRepository = recordRepository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (lessonRepository.count() > 0) {
            return;
        }
        for (long courseId = 1; courseId <= 6; courseId++) {
            List<Lesson> lessons = new ArrayList<>();
            for (int index = 0; index < CHAPTERS.length; index++) {
                Lesson lesson = new Lesson();
                lesson.setCourseId(courseId);
                lesson.setName(CHAPTERS[index]);
                lesson.setSeq(index + 1);
                lesson.setDurationSeconds(DURATIONS[index]);
                lessons.add(lesson);
            }
            lessonRepository.saveAll(lessons);
        }

        EnrolledCourse javaCourse = enroll(1L, "Java 进阶编程实战");
        List<Lesson> javaLessons = lessonRepository.findByCourseIdOrderBySeqAsc(1L);
        record(javaCourse, javaLessons.get(0), 600, true);
        record(javaCourse, javaLessons.get(1), 900, true);
        record(javaCourse, javaLessons.get(2), 480, false);

        EnrolledCourse pythonCourse = enroll(5L, "Python 数据分析入门");
        List<Lesson> pythonLessons = lessonRepository.findByCourseIdOrderBySeqAsc(5L);
        record(pythonCourse, pythonLessons.get(0), 600, true);

        log.info("已初始化 {} 个课时，演示用户 {} 的 2 门课程进度", lessonRepository.count(), DEMO_USER_ID);
    }

    private EnrolledCourse enroll(long courseId, String courseName) {
        EnrolledCourse enrolled = new EnrolledCourse();
        enrolled.setUserId(DEMO_USER_ID);
        enrolled.setCourseId(courseId);
        enrolled.setCourseName(courseName);
        return enrolledRepository.save(enrolled);
    }

    private void record(EnrolledCourse course, Lesson lesson, int seconds, boolean finished) {
        LearningRecord record = new LearningRecord();
        record.setUserId(course.getUserId());
        record.setCourseId(course.getCourseId());
        record.setLessonId(lesson.getId());
        record.setProgressSeconds(seconds);
        record.setFinished(finished);
        recordRepository.save(record);
    }
}