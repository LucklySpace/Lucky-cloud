import { describe, expect, it } from 'vitest'
import { findDepartment, flattenDepartments } from './model'
import type { Department } from './types'

const tree: Department[] = [
  {
    id: 1,
    code: 'HEAD',
    name: '总部',
    sortOrder: 0,
    status: 1,
    children: [
      {
        id: 2,
        parentId: 1,
        code: 'TECH',
        name: '技术中心',
        sortOrder: 0,
        status: 0,
        children: []
      }
    ]
  }
]

describe('organization model', () => {
  it('flattens the tree without losing hierarchy or status', () => {
    expect(flattenDepartments(tree)).toEqual([
      { value: 1, label: '总部（HEAD）', disabled: false },
      { value: 2, label: '　技术中心（TECH）', disabled: true }
    ])
  })

  it('finds a nested department', () => {
    expect(findDepartment(tree, 2)?.code).toBe('TECH')
    expect(findDepartment(tree, 999)).toBeUndefined()
  })
})
