package com.xytang.system.service.impl;

import cn.hutool.core.util.IdUtil;
import com.xytang.common.core.exception.BizException;
import com.xytang.common.core.response.BizCode;
import com.xytang.system.config.MinioProperties;
import com.xytang.system.service.FileService;
import io.minio.BucketExistsArgs;
import io.minio.MakeBucketArgs;
import io.minio.MinioClient;
import io.minio.PutObjectArgs;
import io.minio.errors.MinioException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Set;

/**
 * 文件上传服务实现：图片校验 + MinIO 上传 + 返回可访问 URL。
 *
 * <p>单个图片 ≤5MB，仅 JPG/JPEG/PNG/WebP；对象名按 {@code image/yyyyMM/uuid.ext} 组织，
 * {@code yyyyMM} 按月分目录便于后续按时间清理。bucket 不存在时自动创建（幂等）。</p>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class FileServiceImpl implements FileService {

    /** 单张图片大小上限：5MB */
    private static final long MAX_SIZE = 5L * 1024L * 1024L;

    /** 允许的图片扩展名 */
    private static final Set<String> ALLOWED_EXT = Set.of("jpg", "jpeg", "png", "webp");

    /** 对象名前缀（通用图片目录） */
    private static final String OBJECT_PREFIX = "image";

    private final MinioClient minioClient;
    private final MinioProperties minioProperties;

    /**
     * 上传图片：校验类型/大小 → 确保 bucket → 上传 → 拼接 URL。
     *
     * @param file 图片文件
     * @return 可访问图片 URL
     */
    @Override
    public String uploadImage(MultipartFile file) {
        // 1. 校验空文件与大小
        if (file == null || file.isEmpty() || file.getSize() > MAX_SIZE) {
            throw new BizException(BizCode.PARAM_ERROR, "图片大小不能超过 5MB");
        }
        // 2. 校验扩展名（JPG/JPEG/PNG/WebP）
        String ext = resolveExt(file.getOriginalFilename());
        if (!ALLOWED_EXT.contains(ext)) {
            throw new BizException(BizCode.PARAM_ERROR, "仅支持 JPG/PNG/WebP 图片");
        }
        // 3. 确保 bucket 存在（幂等，避免首次上传失败）
        ensureBucket();
        // 4. 生成对象名并上传
        String objectName = OBJECT_PREFIX + "/"
                + DateTimeFormatter.ofPattern("yyyyMM").format(LocalDate.now()) + "/"
                + IdUtil.simpleUUID() + "." + ext;
        try {
            minioClient.putObject(PutObjectArgs.builder()
                    .bucket(minioProperties.getBucket())
                    .object(objectName)
                    .stream(file.getInputStream(), file.getSize(), -1)
                    .contentType(file.getContentType() == null ? "application/octet-stream" : file.getContentType())
                    .build());
        } catch (MinioException | IOException | InvalidKeyException | NoSuchAlgorithmException e) {
            log.error("MinIO 上传失败: {}", e.getMessage());
            throw new BizException(BizCode.SYS_ERROR, "图片上传失败");
        }
        // 5. 拼接可访问 URL（endpoint + bucket + objectName）
        return minioProperties.getEndpoint() + "/" + minioProperties.getBucket() + "/" + objectName;
    }

    /**
     * 确保 bucket 存在：不存在则创建（幂等）。
     */
    private void ensureBucket() {
        try {
            boolean exists = minioClient.bucketExists(BucketExistsArgs.builder()
                    .bucket(minioProperties.getBucket())
                    .build());
            if (!exists) {
                minioClient.makeBucket(MakeBucketArgs.builder()
                        .bucket(minioProperties.getBucket())
                        .build());
            }
        } catch (MinioException | IOException | InvalidKeyException | NoSuchAlgorithmException e) {
            log.error("MinIO bucket 检查/创建失败: {}", e.getMessage());
            throw new BizException(BizCode.SYS_ERROR, "图片上传失败");
        }
    }

    /**
     * 从文件名解析扩展名（小写，无扩展名返回空串）。
     *
     * @param filename 文件名
     * @return 扩展名
     */
    private String resolveExt(String filename) {
        if (filename == null || !filename.contains(".")) {
            return "";
        }
        return filename.substring(filename.lastIndexOf('.') + 1).toLowerCase();
    }
}