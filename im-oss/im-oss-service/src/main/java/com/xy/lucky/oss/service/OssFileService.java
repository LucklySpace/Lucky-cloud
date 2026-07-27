package com.xy.lucky.oss.service;


import com.xy.lucky.oss.domain.po.OssFilePo;
import com.xy.lucky.rpc.api.oss.vo.FileChunkVo;
import com.xy.lucky.rpc.api.oss.vo.FileUploadProgressVo;
import com.xy.lucky.rpc.api.oss.vo.FileVo;
import org.springframework.http.ResponseEntity;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件服务接口。
 * <p>
 * 所有按 identifier 的操作都需带上 {@code ownerId}（属主用户id）——文件以 {@code (owner_id, identifier)}
 * 为唯一维度存储，操作按属主收口，从而实现对象级授权：调用者只能访问自己属主下的文件。
 */
public interface OssFileService {

    /** 系统/可信内部调用（无终端用户上下文）使用的属主标识。 */
    String SYSTEM_OWNER = "__system__";

    /**
     * 获取分片上传进度
     *
     * @param identifier 文件md5
     * @param ownerId    属主用户id
     * @return 分片上传进度
     */
    FileUploadProgressVo getMultipartUploadProgress(String identifier, String ownerId);

    /**
     * 初始化分片上传任务
     *
     * @param ossFilePo 文件信息
     * @param ownerId   属主用户id
     * @return 响应结果
     */
    FileChunkVo initMultiPartUpload(OssFilePo ossFilePo, String ownerId);

    /**
     * 合并分片上传任务
     *
     * @param identifier 文件md5
     * @param ownerId    属主用户id
     * @return 响应结果
     */
    FileVo mergeMultipartUpload(String identifier, String ownerId);

    /**
     * 判断文件是否存在（秒传命中，属主维度）
     *
     * @param identifier 文件md5
     * @param ownerId    属主用户id
     * @return 文件信息
     */
    FileVo isExits(String identifier, String ownerId);

    /**
     * 上传文件
     *
     * @param identifier 文件md5
     * @param file       文件
     * @param ownerId    属主用户id
     * @return 响应结果
     */
    FileVo uploadFile(String identifier, MultipartFile file, String ownerId);

    /**
     * 分片下载
     *
     * @param identifier 文件md5
     * @param range      范围
     * @param ownerId    属主用户id
     * @return 响应结果
     */
    ResponseEntity<?> downloadFile(String identifier, String range, String ownerId);


    /**
     * 获取文件md5（纯计算，不涉及文件访问，无需属主）
     *
     * @param file 文件
     * @return 文件md5
     */
    FileVo getFileMd5(MultipartFile file);
}
