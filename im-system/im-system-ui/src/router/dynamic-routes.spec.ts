import { describe, expect, it } from 'vitest'
import { buildSidebarTree } from '@/router/dynamic-routes'
import type { MenuTreeNode } from '@/api'

function node(partial: Partial<MenuTreeNode> & Pick<MenuTreeNode, 'id' | 'code' | 'name' | 'menuType'>): MenuTreeNode {
  return { sortOrder: partial.id, status: 1, children: [], ...partial } as MenuTreeNode
}

describe('buildSidebarTree', () => {
  it('保留三级层级：分组 > 容器 > 叶子，并解析叶子路由名', () => {
    const tree: MenuTreeNode[] = [
      node({
        id: 1, code: 'grp.user', name: '用户与关系', menuType: 'GROUP', groupCode: 'user',
        children: [
          node({
            id: 2, parentId: 1, code: 'im.user', name: 'IM 用户', menuType: 'GROUP', groupCode: 'user',
            children: [
              node({ id: 3, parentId: 2, code: 'im.user.list', name: '用户列表', menuType: 'MENU', permission: 'im:user', routePath: 'im/user/list', groupCode: 'user' })
            ]
          })
        ]
      })
    ]
    const result = buildSidebarTree(tree)
    expect(result).toHaveLength(1)
    const group = result[0]
    expect(group.id).toBe('group-user')
    expect(group.titleKey).toBe('menuGroup.user')
    expect(group.children).toHaveLength(1)
    const container = group.children![0]
    expect(container.title).toBe('IM 用户')
    expect(container.routeName).toBeUndefined()
    const leaf = container.children![0]
    expect(leaf.routeName).toBe('ImUserList')
    expect(leaf.permission).toBe('im:user')
    expect(leaf.children).toBeUndefined()
  })

  it('把后端 menu.* 编码映射为独立国际化键，避免 tab 显示原始 code', () => {
    const tree: MenuTreeNode[] = [
      node({
        id: 30, code: 'grp.social', name: '社交关系', menuType: 'GROUP', groupCode: 'social',
        children: [
          node({
            id: 31,
            parentId: 30,
            code: 'menu.im.relationship.requests',
            name: '好友申请',
            menuType: 'MENU',
            permission: 'im:relationship',
            routePath: 'im/relationship/requests',
            groupCode: 'social'
          })
        ]
      })
    ]

    const result = buildSidebarTree(tree)
    const leaf = result[0].children![0]
    expect(leaf.titleKey).toBe('menuCode.menu_im_relationship_requests')
  })

  it('剔除无法解析路由的叶子，并剪掉空容器', () => {
    const tree: MenuTreeNode[] = [
      node({
        id: 10, code: 'grp.x', name: '空组', menuType: 'GROUP', groupCode: 'x',
        children: [
          node({ id: 11, parentId: 10, code: 'x.unknown', name: '未注册', menuType: 'MENU', permission: 'x', routePath: 'im/does-not-exist', groupCode: 'x' })
        ]
      })
    ]
    expect(buildSidebarTree(tree)).toHaveLength(0)
  })

  it('隐藏 status=0 的节点', () => {
    const tree: MenuTreeNode[] = [
      node({ id: 20, code: 'grp.group', name: '群管理', menuType: 'GROUP', groupCode: 'group', status: 0,
        children: [node({ id: 21, parentId: 20, code: 'im.group.list', name: '群列表', menuType: 'MENU', permission: 'im:group', routePath: 'im/group/list', groupCode: 'group' })] })
    ]
    expect(buildSidebarTree(tree)).toHaveLength(0)
  })
})
