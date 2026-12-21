import { request } from './http'

export interface PointAccount {
  userId: number
  nickname?: string
  balance: number
  total: number
}

export interface PointsRecord {
  id: number
  bizNo: string
  reason: string
  change: number
  balanceAfter: number
  createTime: string
}

export type RankingPeriod = 'WEEK' | 'MONTH' | 'ALL'

export interface RankingItem {
  rank: number
  userId: number
  nickname: string
  points: number
}

export interface Ranking {
  period: RankingPeriod
  updatedAt: string
  items: RankingItem[]
}

export const myPoints = () => request<PointAccount>('/it/points/my')

export const pointsRecords = (size = 20) => request<PointsRecord[]>(`/it/points/records?size=${size}`)

export const ranking = (period: RankingPeriod) =>
  request<Ranking>(`/it/rankings?period=${period}&size=10`)