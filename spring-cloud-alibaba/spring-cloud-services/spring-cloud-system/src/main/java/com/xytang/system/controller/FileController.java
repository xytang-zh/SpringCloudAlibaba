package com.xytang.system.controller;

import cn.dev33.satoken.annotation.SaCheckLogin;
import com.xytang.common.core.response.R;
import com.xytang.system.service.FileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/**
 * 文件上传控制器（/api/system/files，需登录）。
 *
 * <p>当前提供图片上传（私信图片消息），返回 MinIO 可访问 URL 供前端发送图片消息时携带。</p>
 */
@Tag(name = "文件上传")
@RestController
@RequestMapping("/files")
@RequiredArgsConstructor
public class FileController {

    private final FileService fileService;

    /**
     * 上传图片（JPG/PNG/WebP，≤5MB）。
     *
     * @param file 图片文件
     * @return 可访问图片 URL
     */
    @Operation(summary = "上传图片（私信图片消息）")
    @PostMapping("/upload")
    @SaCheckLogin
    public R<String> uploadImage(@RequestParam("file") MultipartFile file) {
        return R.ok(fileService.uploadImage(file));
    }
}