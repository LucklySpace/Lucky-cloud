package com.xy.lucky.oss.domain.mapper;

import com.xy.lucky.oss.domain.OssFileUploadProgress;
import com.xy.lucky.oss.domain.po.OssFileImagePo;
import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.rpc.api.oss.vo.FileUploadProgressVo;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;

@Mapper(componentModel = "spring")
public interface FileVoMapper {

    @Mapping(target = "name", source = "fileName")
    @Mapping(target = "identifier", source = "identifier")
    @Mapping(target = "type", source = "fileType")
    @Mapping(target = "size", source = "fileSize")
    @Mapping(target = "scanStatus", source = "scanStatus")
    @Mapping(target = "path", ignore = true)
    @Mapping(target = "thumbnailPath", ignore = true)
    @Mapping(target = "reviewStatus", ignore = true)
    @Mapping(target = "reviewProvider", ignore = true)
    @Mapping(target = "reviewLabel", ignore = true)
    @Mapping(target = "reviewScore", ignore = true)
    @Mapping(target = "reviewTime", ignore = true)
    FileVo toVo(OssFilePo entity);

    @Mapping(target = "name", source = "fileName")
    @Mapping(target = "identifier", source = "identifier")
    @Mapping(target = "type", source = "fileType")
    @Mapping(target = "size", source = "fileSize")
    @Mapping(target = "path", ignore = true)
    @Mapping(target = "thumbnailPath", ignore = true)
    @Mapping(target = "scanStatus", ignore = true)
    FileVo toVo(OssFileImagePo entity);

    FileUploadProgressVo toVo(OssFileUploadProgress entity);
}
