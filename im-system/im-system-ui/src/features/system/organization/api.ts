import { request, secureRequest } from '@/utils/http'
import type {
  Department,
  DepartmentSave,
  Post,
  PostSave,
  UserOrganizationAssignment
} from './types'

const BASE_URL = '/api/v1/system/organization'

export const organizationApi = {
  departmentTree(params?: { keyword?: string; status?: number }) {
    return request<Department[]>({ url: `${BASE_URL}/departments/tree`, method: 'get', params })
  },
  createDepartment(data: DepartmentSave) {
    return secureRequest<Department>({ url: `${BASE_URL}/departments`, method: 'post', data })
  },
  updateDepartment(data: DepartmentSave & { id: number }) {
    return secureRequest<Department>({ url: `${BASE_URL}/departments`, method: 'put', data })
  },
  removeDepartment(id: number) {
    return request<boolean>({ url: `${BASE_URL}/departments/${id}`, method: 'delete' })
  },
  posts(params?: { keyword?: string; departmentId?: number; status?: number }) {
    return request<Post[]>({ url: `${BASE_URL}/posts`, method: 'get', params })
  },
  createPost(data: PostSave) {
    return secureRequest<Post>({ url: `${BASE_URL}/posts`, method: 'post', data })
  },
  updatePost(data: PostSave & { id: number }) {
    return secureRequest<Post>({ url: `${BASE_URL}/posts`, method: 'put', data })
  },
  removePost(id: number) {
    return request<boolean>({ url: `${BASE_URL}/posts/${id}`, method: 'delete' })
  },
  userAssignment(userId: number) {
    return request<UserOrganizationAssignment>({ url: `${BASE_URL}/users/${userId}`, method: 'get' })
  },
  assignUser(userId: number, assignment: UserOrganizationAssignment) {
    return secureRequest<UserOrganizationAssignment>({
      url: `${BASE_URL}/users`,
      method: 'put',
      data: { userId, ...assignment }
    })
  }
}
