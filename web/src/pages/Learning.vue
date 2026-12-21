<template>
  <div class="page">
    <AppHeader title="学习中心" />

    <main>
      <p v-if="error" class="error">{{ error }}</p>

      <section v-if="progress" class="summary">
        <span class="big">{{ progress.learnedLessons }} / {{ progress.totalLessons }}</span>
        <span class="muted">已学课时（共 {{ progress.courses.length }} 门课程）</span>
      </section>

      <div class="layout">
        <aside class="courses">
          <h3>我的课程</h3>
          <button
            v-for="course in progress?.courses ?? []"
            :key="course.courseId"
            :class="['course', { active: course.courseId === selectedId }]"
            @click="select(course.courseId)"
          >
            <div class="row">
              <span class="name">{{ course.courseName }}</span>
              <span class="percent">{{ course.percent }}%</span>
            </div>
            <div class="bar"><i :style="{ width: `${course.percent}%` }"></i></div>
            <span class="muted">
              {{ course.learnedLessons }}/{{ course.totalLessons }} 节
              {{ course.lastLessonName ? `· 最近：${course.lastLessonName}` : '' }}
            </span>
          </button>
          <p v-if="!loading && (progress?.courses.length ?? 0) === 0" class="muted">
            还没有课程，先去对话页让 AI 帮你报名。
          </p>
        </aside>

        <section class="lessons">
          <h3>课表</h3>
          <ul>
            <li v-for="lesson in lessons" :key="lesson.id">
              <div class="lesson-main">
                <span class="seq">{{ lesson.seq }}</span>
                <div>
                  <p class="name">{{ lesson.name }}</p>
                  <span class="muted">{{ Math.round(lesson.durationSeconds / 60) }} 分钟</span>
                </div>
              </div>
              <div class="lesson-actions">
                <span v-if="finished(lesson.id)" class="done">已学完</span>
                <span v-else class="muted">{{ watched(lesson.id) }} 秒</span>
                <button :disabled="reporting" @click="finish(lesson)">学完本节</button>
              </div>
            </li>
          </ul>
          <p v-if="lessons.length === 0" class="muted">选择左侧课程查看课表。</p>
        </section>
      </div>
    </main>
  </div>
</template>

<script setup lang="ts">
import { onMounted, ref } from 'vue'
import AppHeader from '@/components/AppHeader.vue'
import {
  courseLessons,
  courseProgress,
  myProgress,
  reportProgress,
  type LessonItem,
  type LessonProgress,
  type MyProgress
} from '@/api/learning'

const progress = ref<MyProgress | null>(null)
const lessons = ref<LessonItem[]>([])
const lessonProgress = ref<LessonProgress[]>([])
const selectedId = ref(0)
const loading = ref(false)
const reporting = ref(false)
const error = ref('')

function finished(lessonId: number): boolean {
  return lessonProgress.value.find((item) => item.lessonId === lessonId)?.finished ?? false
}

function watched(lessonId: number): number {
  return lessonProgress.value.find((item) => item.lessonId === lessonId)?.progressSeconds ?? 0
}

async function loadProgress() {
  progress.value = await myProgress()
}

async function select(courseId: number) {
  selectedId.value = courseId
  const [lessonList, records] = await Promise.all([courseLessons(courseId), courseProgress(courseId)])
  lessons.value = lessonList
  lessonProgress.value = records
}

async function finish(lesson: LessonItem) {
  reporting.value = true
  error.value = ''
  try {
    await reportProgress(lesson.courseId, lesson.id, lesson.durationSeconds, true)
    await Promise.all([loadProgress(), select(lesson.courseId)])
  } catch (err) {
    error.value = err instanceof Error ? err.message : '上报失败'
  } finally {
    reporting.value = false
  }
}

onMounted(async () => {
  loading.value = true
  try {
    await loadProgress()
    const first = progress.value?.courses[0]
    if (first) {
      await select(first.courseId)
    }
  } catch (err) {
    error.value = err instanceof Error ? err.message : '加载失败'
  } finally {
    loading.value = false
  }
})
</script>

<style scoped>
main {
  max-width: 1040px;
  margin: 0 auto;
  padding: 24px;
}

.summary {
  display: flex;
  align-items: baseline;
  gap: 10px;
  margin-bottom: 18px;
}

.big {
  font-size: 26px;
  font-weight: 600;
}

.muted {
  color: var(--text-muted);
  font-size: 12px;
}

.layout {
  display: grid;
  grid-template-columns: 300px 1fr;
  gap: 18px;
  align-items: start;
}

.courses,
.lessons {
  background: var(--surface);
  border: 1px solid var(--border);
  border-radius: 12px;
  padding: 16px;
}

h3 {
  margin: 0 0 12px;
  font-size: 14px;
}

.course {
  display: flex;
  flex-direction: column;
  gap: 8px;
  width: 100%;
  text-align: left;
  padding: 12px;
  margin-bottom: 8px;
  border-radius: 10px;
  border: 1px solid var(--border);
  background: var(--bg);
  color: var(--text);
  cursor: pointer;
}

.course.active {
  border-color: var(--brand);
  box-shadow: inset 2px 0 0 var(--brand);
}

.row {
  display: flex;
  justify-content: space-between;
  gap: 8px;
  font-size: 13px;
}

.name {
  margin: 0;
  font-size: 13px;
  font-weight: 500;
}

.percent {
  color: var(--text-muted);
  font-size: 12px;
}

.bar {
  height: 4px;
  border-radius: 999px;
  background: rgba(23, 23, 23, 0.08);
  overflow: hidden;
}

.bar i {
  display: block;
  height: 100%;
  background: var(--brand);
}

ul {
  list-style: none;
  margin: 0;
  padding: 0;
  display: flex;
  flex-direction: column;
  gap: 8px;
}

li {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: 12px;
  padding: 10px 12px;
  border-radius: 10px;
  background: var(--bg);
}

.lesson-main {
  display: flex;
  align-items: center;
  gap: 10px;
}

.seq {
  width: 22px;
  height: 22px;
  display: grid;
  place-items: center;
  border-radius: 50%;
  background: var(--surface);
  border: 1px solid var(--border);
  font-size: 11px;
  color: var(--text-muted);
}

.lesson-actions {
  display: flex;
  align-items: center;
  gap: 10px;
}

.done {
  font-size: 12px;
  color: #0a7f47;
}

.lesson-actions button {
  padding: 5px 12px;
  border-radius: 8px;
  border: 1px solid var(--border);
  background: var(--surface);
  color: var(--text);
  font-size: 12px;
  cursor: pointer;
}

.lesson-actions button:disabled {
  opacity: 0.5;
  cursor: not-allowed;
}

.error {
  color: #e8463a;
  font-size: 13px;
}
</style>