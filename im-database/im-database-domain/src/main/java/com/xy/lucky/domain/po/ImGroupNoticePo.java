package com.xy.lucky.domain.po;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.xy.lucky.domain.BasePo;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;
import lombok.experimental.Accessors;

/**
 * 群公告。
 */
@Data
@Accessors(chain = true)
@NoArgsConstructor
@AllArgsConstructor
@Schema(description = "群公告")
@TableName("im_group_notice")
public class ImGroupNoticePo extends BasePo {

    /**
     * 公告主键 ID。
     */
    @TableId("id")
    private Long id;

    /**
     * 群 ID。
     */
    @TableField("group_id")
    private Long groupId;

    /**
     * 公告内容。
     */
    @TableField("notice_content")
    private String noticeContent;

    /**
     * 是否置顶。
     */
    @TableField("is_top")
    private Short isTop;

    /**
     * 发布人 ID。
     */
    @TableField("publisher_id")
    private Long publisherId;

    /**
     * 公告版本号。
     */
    @TableField("notice_version")
    private Long noticeVersion;
}
