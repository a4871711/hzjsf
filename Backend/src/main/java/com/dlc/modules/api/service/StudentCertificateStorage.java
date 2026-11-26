package com.dlc.modules.api.service;

import com.dlc.common.exception.RRException;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;
import javax.imageio.ImageIO;
import javax.imageio.ImageReader;
import javax.imageio.stream.ImageInputStream;
import javax.servlet.http.HttpServletResponse;
import java.awt.image.BufferedImage;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Iterator;
import java.util.UUID;

/** 认证照片存放在部署目录之外，仅通过有权限的接口读取。 */
@Component
public class StudentCertificateStorage {
    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final long MAX_PIXELS = 16000000L;
    private final Path root = Paths.get(System.getProperty("student.certification.storage-dir",
            System.getProperty("user.home") + "/hzjsf-data/student-certificates")).toAbsolutePath().normalize();

    public String upload(Long userId, MultipartFile file) throws IOException {
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new RRException("请上传5MB以内的学生证照片");
        }
        // 阿里规约：检查真实图像格式与像素尺寸，不能仅信任文件名和 Content-Type。
        try (InputStream input = file.getInputStream(); ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            if (imageInput == null) throw new RRException("照片格式不支持，请使用 JPG 或 PNG");
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) throw new RRException("照片格式不支持，请使用 JPG 或 PNG");
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!"JPEG".equalsIgnoreCase(format) && !"PNG".equalsIgnoreCase(format)) {
                    throw new RRException("照片格式不支持，请使用 JPG 或 PNG");
                }
                reader.setInput(imageInput);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                    throw new RRException("照片分辨率过大，请压缩后上传");
                }
                BufferedImage image = reader.read(0);
                String key = userId + "/" + UUID.randomUUID().toString() + ".png";
                Path target = resolve(key);
                Files.createDirectories(target.getParent());
                // 重新编码去掉证件照片中的位置等元数据，并避免原始上传内容被执行。
                if (!ImageIO.write(image, "png", target.toFile())) throw new IOException("认证照片保存失败");
                return key;
            } finally {
                reader.dispose();
            }
        }
    }

    public void validateOwnedPhoto(Long userId, String key) {
        if (key == null || !key.startsWith(userId + "/") || !Files.isRegularFile(resolve(key))) {
            throw new RRException("请重新上传本人学生证照片");
        }
    }

    public void write(String key, HttpServletResponse response) throws IOException {
        Path photo = resolve(key);
        if (!Files.isRegularFile(photo)) throw new RRException("认证照片不存在");
        response.setContentType("image/png");
        response.setHeader("Cache-Control", "no-store");
        response.setHeader("X-Content-Type-Options", "nosniff");
        Files.copy(photo, response.getOutputStream());
    }

    private Path resolve(String key) {
        if (key == null || !key.matches("[0-9]+/[a-f0-9-]{36}\\.png")) {
            throw new RRException("认证照片标识不合法");
        }
        return root.resolve(key).normalize();
    }
}
