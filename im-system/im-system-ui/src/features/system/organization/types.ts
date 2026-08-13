export interface Department {
  id: number
  parentId?: number
  code: string
  name: string
  leaderUserId?: number
  phone?: string
  email?: string
  sortOrder: number
  status: number
  createdAt?: string
  updatedAt?: string
  children: Department[]
}

export interface DepartmentSave {
  id?: number
  parentId?: number
  code: string
  name: string
  leaderUserId?: number
  phone?: string
  email?: string
  sortOrder: number
  status: number
}

export interface Post {
  id: number
  departmentId?: number
  code: string
  name: string
  description?: string
  sortOrder: number
  status: number
  createdAt?: string
  updatedAt?: string
}

export interface PostSave {
  id?: number
  departmentId?: number
  code: string
  name: string
  description?: string
  sortOrder: number
  status: number
}

export interface UserOrganizationAssignment {
  departmentId?: number
  postIds: number[]
}

export interface DepartmentOption {
  value: number
  label: string
  disabled: boolean
}
