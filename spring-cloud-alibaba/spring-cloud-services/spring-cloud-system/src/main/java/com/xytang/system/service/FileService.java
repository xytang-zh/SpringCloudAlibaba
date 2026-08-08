package com.xytang.system.service;

import org.springframework.web.multipart.MultipartFile;

/**
 * 文件上传服务：对接 MinIO 对象存储，返回可访问 URL。
 *
 * <p>当前仅开放图片上传（私信图片消息使用），后续可扩展通用文件类型。</p>
 */
public interface FileService {

    /**
     * 上传图片到 MinIO。
     *
     * @param file 图片文件（JPG/PNG/WebP，≤5MB）
     * @return 可访问的图片 URL
     */
    String uploadImage(MultipartFile file);
}