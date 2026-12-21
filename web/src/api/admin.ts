import { request } from './http'

export interface AdminCourse {
  id: number
  name: string
  summary?: string
  price: number
  lessonCount: number
  level: string
  status: 'ON' | 'OFF'
}

export interface AdminTemplate {
  id: number
  title: string
  type: 'CASH' | 'DISCOUNT'
  threshold: number
  discount: number
  total: number
  stock: number
  beginTime: string
  endTime: string
  status: 'ON' | 'OFF'
}

export interface AdminUser {
  id: number
  phone: string
  name: string
  role: string
  createTime: string
}

export interface AdminOrder {
  orderNo: string
  courseId: number
  courseName: string
  amount: number
  couponId?: number
  discount: number
  status: string
  createTime: string
  payTime?: string
}

export interface AdminOverview {
  courses: number
  coupons: number
  users: number
  totalOrders: number
  paidOrders: number
  revenue: number
  enrolledCourses: number
  finishedLessons: number
}

export const overview = () => request<AdminOverview>('/ar/admin/overview')

export const listCourses = () => request<AdminCourse[]>('/ar/admin/courses')

export const createCourse = (body: Record<string, unknown>) =>
  request<AdminCourse>('/ar/admin/courses', { method: 'POST', body: JSON.stringify(body) })

export const updateCourse = (id: number, body: Record<string, unknown>) =>
  request<AdminCourse>(`/ar/admin/courses/${id}`, { method: 'PUT', body: JSON.stringify(body) })

export const changeCourseStatus = (id: number, status: 'ON' | 'OFF') =>
  request<AdminCourse>(`/ar/admin/courses/${id}/status?status=${status}`, { method: 'POST' })

export const listTemplates = () => request<AdminTemplate[]>('/ar/admin/coupons')

export const createTemplate = (body: Record<string, unknown>) =>
  request<AdminTemplate>('/ar/admin/coupons', { method: 'POST', body: JSON.stringify(body) })

export const updateTemplate = (id: number, body: Record<string, unknown>) =>
  request<AdminTemplate>(`/ar/admin/coupons/${id}`, { method: 'PUT', body: JSON.stringify(body) })

export const grantCoupon = (templateId: number, userId: number) =>
  request<unknown>(`/ar/admin/coupons/${templateId}/grant?userId=${userId}`, { method: 'POST' })

export const listUsers = () => request<AdminUser[]>('/ar/admin/users')

export const listOrders = () => request<AdminOrder[]>('/ar/admin/orders')