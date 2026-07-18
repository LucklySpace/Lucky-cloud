package com.xy.lucky.system.function.rbac.dto;

import com.xy.lucky.system.function.rbac.domain.SysMenuPo;

import java.util.ArrayList;
import java.util.List;

public record MenuTreeVo(
        SysMenuPo menu,
        List<MenuTreeVo> children
) {
    public static MenuTreeVo of(SysMenuPo menu) {
        return new MenuTreeVo(menu, new ArrayList<>());
    }
}
