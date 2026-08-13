import type { Department, DepartmentOption } from './types'

export function flattenDepartments(tree: Department[], depth = 0): DepartmentOption[] {
  return tree.flatMap((department) => [
    {
      value: department.id,
      label: `${'　'.repeat(depth)}${department.name}（${department.code}）`,
      disabled: department.status !== 1
    },
    ...flattenDepartments(department.children || [], depth + 1)
  ])
}

export function findDepartment(tree: Department[], id?: number): Department | undefined {
  if (!id) return undefined
  for (const department of tree) {
    if (department.id === id) return department
    const child = findDepartment(department.children || [], id)
    if (child) return child
  }
  return undefined
}
