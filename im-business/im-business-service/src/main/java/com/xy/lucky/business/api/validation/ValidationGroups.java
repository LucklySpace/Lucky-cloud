package com.xy.lucky.business.api.validation;

/**
 * 参数校验分组，供 API DTO 按场景声明 {@code @Validated} 分组。
 */
public interface ValidationGroups {

    interface Create {
    }

    interface Update {
    }

    interface Delete {
    }

    interface Query {
    }

    interface Approve {
    }

    interface KickMember {
    }

    interface SetAdmin {
    }

    interface TransferOwner {
    }

    interface SetJoinMode {
    }

    interface MuteMember {
    }

    interface MuteAll {
    }

    interface DismissGroup {
    }
}
