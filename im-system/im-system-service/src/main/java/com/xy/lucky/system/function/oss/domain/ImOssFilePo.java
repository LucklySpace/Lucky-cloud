package com.xy.lucky.system.function.oss.domain;

import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.experimental.Accessors;

import java.time.LocalDateTime;

@Data
@Accessors(chain = true)
@TableName("im_oss_file")
public class ImOssFilePo {

    @TableId("id")
    private String id;

    @TableField("upload_id")
    private String uploadId;

    @TableField("bucket_name")
    private String bucketName;

    @TableField("identifier")
    private String identifier;

    @TableField("file_name")
    private String fileName;

    @TableField("file_type")
    private String fileType;

    @TableField("object_key")
    private String objectKey;

    @TableField("content_type")
    private String contentType;

    @TableField("suffix")
    private String suffix;

    @TableField("file_size")
    private Long fileSize;

    @TableField("part_size")
    private Long partSize;

    @TableField("part_num")
    private Integer partNum;

    @TableField("is_finish")
    private Integer finish;

    @TableField("create_time")
    private LocalDateTime createTime;
}
