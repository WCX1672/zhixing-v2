import { request } from './http'

export interface CourseProgress {
  courseId: number
  courseName: string
  totalLessons: number
  learnedLessons: number
  percent: number
  lastLessonName?: string
  updateTime: string
}

export interface MyProgress {
  courses: CourseProgress[]
  totalLessons: number
  learnedLessons: number
}

export interface LessonItem {
  id: number
  courseId: number
  name: string
  seq: number
  durationSeconds: number
}

export interface LessonProgress {
  lessonId: number
  progressSeconds: number
  finished: boolean
}

export const myProgress = () => request<MyProgress>('/ls/progress/my')

export const courseLessons = (courseId: number) =>
  request<LessonItem[]>(`/ls/courses/${courseId}/lessons`)

export const courseProgress = (courseId: number) =>
  request<LessonProgress[]>(`/ls/progress/course/${courseId}`)

export const reportProgress = (courseId: number, lessonId: number, seconds: number, finished: boolean) =>
  request<void>('/ls/progress/report', {
    method: 'POST',
    body: JSON.stringify({ courseId, lessonId, seconds, finished })
  })