package com.dlc.modules.sys.service;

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
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.Iterator;
import java.util.UUID;

/**
 * 门店自定义收支（其他收入/退费）凭证图片存储组件。
 * 存放在 WAR 部署目录之外（默认 ~/hzjsf-data/other-income-vouchers），重新编码剥离元数据并防路径穿越。
 */
@Component
public class OtherIncomeVoucherStorage {

    private static final long MAX_BYTES = 5L * 1024 * 1024;
    private static final long MAX_PIXELS = 16000000L;
    private static final DateTimeFormatter YM_FMT = DateTimeFormatter.ofPattern("yyyyMM");

    private final Path root = Paths.get(System.getProperty(
            "other.income.voucher.storage-dir",
            System.getProperty("user.home") + "/hzjsf-data/other-income-vouchers"
    )).toAbsolutePath().normalize();

    public String upload(MultipartFile file) throws IOException {
        if (file == null || file.isEmpty() || file.getSize() > MAX_BYTES) {
            throw new RRException("请上传5MB以内的凭证图片");
        }
        try (InputStream input = file.getInputStream();
             ImageInputStream imageInput = ImageIO.createImageInputStream(input)) {
            if (imageInput == null) {
                throw new RRException("图片格式不支持，请使用 JPG 或 PNG");
            }
            Iterator<ImageReader> readers = ImageIO.getImageReaders(imageInput);
            if (!readers.hasNext()) {
                throw new RRException("图片格式不支持，请使用 JPG 或 PNG");
            }
            ImageReader reader = readers.next();
            try {
                String format = reader.getFormatName();
                if (!"JPEG".equalsIgnoreCase(format) && !"PNG".equalsIgnoreCase(format)) {
                    throw new RRException("图片格式不支持，请使用 JPG 或 PNG");
                }
                reader.setInput(imageInput);
                if ((long) reader.getWidth(0) * reader.getHeight(0) > MAX_PIXELS) {
                    throw new RRException("图片分辨率过大，请压缩后上传");
                }
                BufferedImage image = reader.read(0);
                String key = LocalDate.now().format(YM_FMT) + "/" + UUID.randomUUID().toString() + ".png";
                Path target = resolve(key);
                Files.createDirectories(target.getParent());
                if (!ImageIO.write(image, "png", target.toFile())) {
                    throw new IOException("凭证图片保存失败");
                }
                return key;
            } finally {
                reader.dispose();
            }
        }
    }

    public void validateKey(String key) {
        if (key == null || !key.matches("[0-9]{6}/[a-f0-9-]{36}\\.png")) {
            throw new RRException("凭证图片标识不合法");
        }
    }

    public void write(String key, HttpServletResponse response) throws IOException {
        Path photo = resolve(key);
        if (!Files.isRegularFile(photo)) {
            throw new RRException("凭证图片不存在", 404);
        }
        response.setContentType("image/png");
        response.setHeader("Cache-Control", "private, max-age=86400");
        response.setHeader("X-Content-Type-Options", "nosniff");
        Files.copy(photo, response.getOutputStream());
    }

    private Path resolve(String key) {
        validateKey(key);
        Path target = root.resolve(key).normalize();
        if (!target.startsWith(root)) {
            throw new RRException("凭证图片标识不合法");
        }
        return target;
    }
}
