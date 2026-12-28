import { api } from './http'

export interface PageResult<T> {
  total: number
  pageNo: number
  pageSize: number
  records: T[]
}

// ---------- 晋升评审 ----------
export interface ReviewVO {
  id: number
  reviewNo: string
  reviewName: string
  year: number
  deptId: number
  deptName: string
  planId: number | null
  planName: string
  targetPositionId: number | null
  targetPositionName: string
  targetLevel: string
  reviewDate: string | null
  passLine: number
  voteRatio: number
  status: number
  chairmanId: number | null
  chairmanName: string
  memberCount: number
  candidateCount: number
  remark: string | null
  createTime: string
}

export interface ReviewForm {
  reviewName: string
  year: number
  deptId: number
  planId?: number | null
  targetPositionId?: number | null
  targetLevel?: string
  reviewDate?: string | null
  passLine?: number
  voteRatio?: number
  chairmanId?: number | null
  remark?: string
  status?: number
}

export interface MemberVO {
  id: number
  reviewId: number
  employeeId: number
  employeeName: string
  employeeNo: string
  deptId: number
  deptName: string
  roleType: string
  scoreWeight: number
}

export interface ReviewCandidateVO {
  id: number
  employeeId: number
  employeeName: string
  employeeNo: string
  deptName: string
  positionName: string
  comprehensiveScore: number
  qualified: number
  failReasons: string | null
  status: number
  finalScore: number | null
  result: string | null
  votePass: number
  voteReject: number
  voteAbstain: number
  scoredCount: number
}

export interface ReviewVoteVO {
  id: number
  candidateId: number
  candidateEmployeeId: number
  candidateName: string
  memberId: number
  memberName: string
  vote: string
  voteTime: string
  remark: string | null
}

export interface ReviewDetail {
  review: ReviewVO
  members: MemberVO[]
  candidates: ReviewCandidateVO[]
  votes: ReviewVoteVO[]
}

export interface ReviewQuery {
  pageNo: number
  pageSize: number
  keyword?: string
  status?: number | null
  deptId?: number | null
  year?: number | null
}

export interface CloseResult {
  candidateTotal: number
  passed: number
  failed: number
  message: string
}

export const listReviews = (params: ReviewQuery) =>
  api.get<PageResult<ReviewVO>>('/promotion/reviews', params as unknown as Record<string, unknown>)

export const getReviewDetail = (id: number) => api.get<ReviewDetail>(`/promotion/reviews/${id}`)

export const createReview = (data: ReviewForm) => api.post<number>('/promotion/reviews', data)

export const updateReview = (id: number, data: ReviewForm) =>
  api.put<number>(`/promotion/reviews/${id}`, data)

export const addReviewMember = (id: number, data: { employeeId: number; roleType?: string; scoreWeight?: number }) =>
  api.post<number>(`/promotion/reviews/${id}/members`, data)

export const removeReviewMember = (id: number, memberId: number) =>
  api.del<void>(`/promotion/reviews/${id}/members/${memberId}`)

export const listReviewCandidates = (id: number) =>
  api.get<ReviewCandidateVO[]>(`/promotion/reviews/${id}/candidates`)

export const saveReviewScores = (
  id: number,
  data: { candidateId: number; items: { memberId: number; score: number; comment?: string }[] },
) => api.post<void>(`/promotion/reviews/${id}/scores`, data)

export const listReviewVotes = (id: number) => api.get<ReviewVoteVO[]>(`/promotion/reviews/${id}/votes`)

export const castReviewVote = (
  id: number,
  data: { candidateId: number; memberId: number; vote: string; remark?: string },
) => api.post<void>(`/promotion/reviews/${id}/votes`, data)

export const closeReview = (id: number) => api.post<CloseResult>(`/promotion/reviews/${id}/close`)

// ---------- 晋升流程 ----------
export interface FlowVO {
  id: number
  flowNo: string
  employeeId: number
  employeeName: string
  employeeNo: string
  deptId: number
  deptName: string
  candidateId: number | null
  targetPositionId: number | null
  targetPositionName: string
  targetLevel: string
  currentNode: string
  currentNodeName: string
  status: number
  startDate: string | null
  finishDate: string | null
  initiatorId: number | null
  initiatorName: string
  remark: string | null
  nodeCount: number
  doneCount: number
  createTime: string
}

export interface FlowNodeVO {
  id: number
  flowId: number
  nodeCode: string
  nodeName: string
  seqNo: number
  status: number
  handlerId: number | null
  handlerName: string
  handleTime: string | null
  comment: string | null
}

export interface FlowDetail {
  flow: FlowVO
  nodes: FlowNodeVO[]
}

export interface FlowForm {
  employeeId: number
  candidateId?: number | null
  targetPositionId?: number | null
  targetLevel?: string
  startDate?: string | null
  remark?: string
}

export interface FlowQuery {
  pageNo: number
  pageSize: number
  keyword?: string
  status?: number | null
  deptId?: number | null
}

export const listFlows = (params: FlowQuery) =>
  api.get<PageResult<FlowVO>>('/promotion/flows', params as unknown as Record<string, unknown>)

export const getFlowDetail = (id: number) => api.get<FlowDetail>(`/promotion/flows/${id}`)

export const createFlow = (data: FlowForm) => api.post<number>('/promotion/flows', data)

export const completeFlowNode = (id: number, nodeId: number, comment?: string, reject = false) =>
  api.post<void>(`/promotion/flows/${id}/nodes/${nodeId}/complete`, { comment, reject })

export const terminateFlow = (id: number) => api.post<void>(`/promotion/flows/${id}/terminate`)
