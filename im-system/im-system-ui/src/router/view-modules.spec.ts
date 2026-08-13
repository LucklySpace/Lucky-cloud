import { describe, expect, it } from 'vitest'
import { resolveViewModule } from './view-modules'

describe('system view module registry', () => {
  it.each([
    ['/system/organization/manage', 'SystemOrganizationManage', 'system:organization'],
    ['system/dictionary/manage', 'SystemDictionaryManage', 'system:dictionary']
  ])('安全解析后台路由 %s', (path, name, permission) => {
    const module = resolveViewModule(path)

    expect(module?.name).toBe(name)
    expect(module?.permission).toBe(permission)
    expect(module?.component).toBeTypeOf('function')
  })
})
