package com.xy.lucky.auth.api.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

import java.io.Serial;
import java.io.Serializable;
import java.util.List;

/**
 * IM 连接节点元数据
 *
 * <p>描述一个 im-connect 服务节点的连接信息，由登录响应携带给客户端。
 * 客户端应按 {@code priority}（值越小优先级越高）选择最优节点建立 WebSocket 连接。
 */
@Data
@Accessors(chain = true)
@Builder
@AllArgsConstructor
@NoArgsConstructor
@Schema(description = "连接节点信息")
public class ConnectEndpointVo implements Serializable {

    @Serial
    private static final long serialVersionUID = 1L;

    @Schema(description = "区域")
    private String region;

    @Schema(description = "优先级")
    private Integer priority;

    @Schema(description = "端点")
    private String endpoint;

    @Schema(description = "websocket 路径")
    private String wsPath;

    @Schema(description = "协议", example = "[\"proto\",\"json\"]")
    private List<String> protocols;

    @Schema(description = "创建时间戳")
    private Long createdAt;

}
