import { request } from './http'

export interface PreOrder {
  orderNo: string
  courseId: number
  courseName: string
  amount: number
  couponId?: number
  discount: number
  expireTime: string
}

export interface OrderItem {
  orderNo: string
  courseId: number
  courseName: string
  amount: number
  couponId?: number
  discount: number
  status: 'PRE_PLACED' | 'PAID' | 'CANCELLED'
  createTime: string
  payTime?: string
}

export const myOrders = () => request<OrderItem[]>('/ts/orders/my')

export const preOrder = (courseId: number, couponId?: number) =>
  request<PreOrder>('/ts/orders/pre', {
    method: 'POST',
    body: JSON.stringify({ courseId, couponId })
  })

export const placeOrder = (orderNo: string) =>
  request<OrderItem>('/ts/orders', {
    method: 'POST',
    body: JSON.stringify({ orderNo })
  })