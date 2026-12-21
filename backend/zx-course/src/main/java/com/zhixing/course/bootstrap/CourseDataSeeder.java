package com.zhixing.course.bootstrap;

import com.zhixing.course.domain.Course;
import com.zhixing.course.repo.CourseRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;

@Component
public class CourseDataSeeder implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(CourseDataSeeder.class);

    private final CourseRepository repository;

    public CourseDataSeeder(CourseRepository repository) {
        this.repository = repository;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (repository.count() > 0) {
            return;
        }
        repository.saveAll(List.of(
                course("Java 进阶编程实战", "面向已有 Java 基础的同学，覆盖并发、JVM 调优与工程规范",
                        "1680.00", 128, "INTERMEDIATE"),
                course("Java 高级架构与微服务", "Spring Cloud Alibaba 微服务架构设计与落地",
                        "2680.00", 156, "ADVANCED"),
                course("Java 大数据处理与分析", "Hadoop、Spark 与实时计算链路",
                        "2280.00", 96, "ADVANCED"),
                course("互联网产品运营实战", "从 0 到 1 的产品运营方法论与案例拆解",
                        "980.00", 64, "BEGINNER"),
                course("Python 数据分析入门", "零基础掌握 NumPy、Pandas 与可视化",
                        "880.00", 72, "BEGINNER"),
                course("前端工程化实践", "Vite、TypeScript 与组件库设计",
                        "1180.00", 88, "INTERMEDIATE")));
        log.info("已初始化 {} 门演示课程", repository.count());
    }

    private Course course(String name, String summary, String price, int lessonCount, String level) {
        Course course = new Course();
        course.setName(name);
        course.setSummary(summary);
        course.setPrice(new BigDecimal(price));
        course.setLessonCount(lessonCount);
        course.setLevel(level);
        return course;
    }
}