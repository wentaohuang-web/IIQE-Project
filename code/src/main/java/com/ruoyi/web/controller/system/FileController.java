package com.ruoyi.web.controller.system;

import com.ruoyi.common.core.domain.AjaxResult;
import com.ruoyi.common.util.CompatUtils;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Set;
import java.util.UUID;

/**
 * B-P0-6 修复: 实现真正的文件上传 + 路径遍历防护
 * - 使用 UUID 重命名文件，杜绝 ../path traversal
 * - 白名单校验文件扩展名
 * - 限制文件大小 (由 Spring 配置 + 此处双重校验)
 */
@RestController
@RequestMapping("/system/file")
public class FileController {

    /** 上传目录, 从配置读取, 默认 ./uploads */
    @Value("${file.upload-dir:./uploads}")
    private String uploadDir;

    /** 允许的文件扩展名白名单 */
        private static final Set<String> ALLOWED_EXTENSIONS = CompatUtils.setOf(
            "jpg", "jpeg", "png", "gif", "webp", "bmp",  // 图片
            "pdf", "doc", "docx", "xls", "xlsx"           // 文档
    );

    /** 最大文件大小: 10MB */
    private static final long MAX_FILE_SIZE = 10 * 1024 * 1024;

    @PostMapping("/upload")
    @PreAuthorize("@ss.hasPermi('iiqe:file:upload')")
    public AjaxResult upload(@RequestParam("file") MultipartFile file) {
        if (file == null || file.isEmpty()) {
            return AjaxResult.error("文件不能为空");
        }

        // 大小校验
        if (file.getSize() > MAX_FILE_SIZE) {
            return AjaxResult.error("文件大小不能超过 10MB");
        }

        // 提取并校验扩展名 (白名单)
        String originalName = file.getOriginalFilename();
        String ext = "";
        if (originalName != null && originalName.contains(".")) {
            ext = originalName.substring(originalName.lastIndexOf('.') + 1).toLowerCase();
        }
        if (ext.isEmpty() || !ALLOWED_EXTENSIONS.contains(ext)) {
            return AjaxResult.error("不支持的文件类型: " + ext);
        }

        // 使用 UUID 重命名, 彻底杜绝路径遍历攻击
        String safeFileName = UUID.randomUUID().toString().replace("-", "") + "." + ext;

        try {
            Path uploadPath = Paths.get(uploadDir).toAbsolutePath().normalize();
            Files.createDirectories(uploadPath);
            Path targetPath = uploadPath.resolve(safeFileName).normalize();

            // 二次校验: 确保最终路径仍在 uploadDir 内
            if (!targetPath.startsWith(uploadPath)) {
                return AjaxResult.error("非法文件路径");
            }

            file.transferTo(targetPath.toFile());

            String url = "/uploads/" + safeFileName;
            return AjaxResult.success(url);
        } catch (IOException e) {
            return AjaxResult.error("文件保存失败: " + e.getMessage());
        }
    }
}
