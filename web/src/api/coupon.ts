import { request } from './http'

export interface CouponTemplate {
  id: number
  title: string
  type: 'CASH' | 'DISCOUNT'
  threshold: number
  discount: number
  remaining: number
  beginTime: string
  endTime: string
  received: boolean
}

export interface UserCoupon {
  id: number
  templateId: number
  title: string
  type: 'CASH' | 'DISCOUNT'
  threshold: number
  discount: number
  status: 'UNUSED' | 'USED' | 'EXPIRED'
  receiveTime: string
  expireTime: string
  useTime?: string
}

export const availableCoupons = () => request<CouponTemplate[]>('/cp/coupons')

export const receiveCoupon = (templateId: number) =>
  request<UserCoupon>(`/cp/coupons/${templateId}/receive`, { method: 'POST' })

export const myCoupons = (status?: string) =>
  request<UserCoupon[]>(`/cp/coupons/my${status ? `?status=${status}` : ''}`)