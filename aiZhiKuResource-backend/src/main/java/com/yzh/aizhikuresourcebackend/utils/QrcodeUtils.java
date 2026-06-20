package com.yzh.aizhikuresourcebackend.utils;

import com.google.zxing.BarcodeFormat;
import com.google.zxing.WriterException;
import com.google.zxing.client.j2se.MatrixToImageWriter;
import com.google.zxing.common.BitMatrix;
import com.google.zxing.qrcode.QRCodeWriter;
import com.yzh.aizhikuresourcebackend.exception.BusinessException;
import com.yzh.aizhikuresourcebackend.exception.ErrorCode;
import lombok.extern.slf4j.Slf4j;

import javax.imageio.ImageIO;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.Base64;

/**
 * 二维码生成器
 *
 * @author yzh
 * @since 2026/6/20
 **/
@Slf4j
public class QrcodeUtils {

    /**
     * 使用 ZXing 生成二维码的 Base64 Data URL（带中间图标）
     *
     * @param content 二维码内容
     * @param width   宽度
     * @param height  高度
     * @return Base64 编码的 Data URL（data:image/png;base64,...）
     */
    public static String generateQrCodeBase64(String content, int width, int height) {
        try {
            QRCodeWriter writer = new QRCodeWriter();
            BitMatrix matrix = writer.encode(content, BarcodeFormat.QR_CODE, width, height);

            // 将 BitMatrix 转为 BufferedImage
            BufferedImage qrImage = MatrixToImageWriter.toBufferedImage(matrix);

            // 在二维码中间绘制图标
            int iconSize = width / 5;  // 图标大小为二维码的 1/5
            int iconX = (width - iconSize) / 2;
            int iconY = (height - iconSize) / 2;

            Graphics2D g2d = qrImage.createGraphics();

            // 绘制白色圆形背景
            int padding = 4;
            g2d.setColor(Color.WHITE);
            g2d.fillOval(iconX - padding, iconY - padding, iconSize + padding * 2, iconSize + padding * 2);

            // 加载 favicon.ico 作为图标
            BufferedImage faviconImage = loadFavicon();
            if (faviconImage != null) {
                // 绘制圆形裁剪的图标
                BufferedImage circularIcon = createCircularImage(faviconImage, iconSize);
                g2d.drawImage(circularIcon, iconX, iconY, null);
            } else {
                // 使用默认图标（绿色圆形 + 白色文字 "微"）
                drawDefaultIcon(g2d, iconX, iconY, iconSize);
            }

            g2d.dispose();

            // 转为 Base64
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            ImageIO.write(qrImage, "PNG", outputStream);

            byte[] imageBytes = outputStream.toByteArray();
            String base64 = Base64.getEncoder().encodeToString(imageBytes);
            return "data:image/png;base64," + base64;
        } catch (WriterException | IOException e) {
            log.error("生成二维码失败", e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "生成二维码失败");
        }
    }

    /**
     * 给已有的二维码图片添加中间图标
     * 用于处理微信 API 返回的二维码图片
     *
     * @param qrcodeBytes 二维码图片字节数组
     * @param width       目标宽度
     * @param height      目标高度
     * @return Base64 编码的 Data URL（data:image/png;base64,...）
     */
    public static String addIconToQrcode(byte[] qrcodeBytes, int width, int height) {
        try {
            // 读取二维码图片
            BufferedImage qrImage = ImageIO.read(new java.io.ByteArrayInputStream(qrcodeBytes));
            if (qrImage == null) {
                log.warn("无法读取二维码图片，使用原始数据");
                String base64 = Base64.getEncoder().encodeToString(qrcodeBytes);
                return "data:image/png;base64," + base64;
            }

            // 调整尺寸
            if (qrImage.getWidth() != width || qrImage.getHeight() != height) {
                BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
                Graphics2D g = resized.createGraphics();
                g.setRenderingHint(RenderingHints.KEY_INTERPOLATION, RenderingHints.VALUE_INTERPOLATION_BILINEAR);
                g.drawImage(qrImage, 0, 0, width, height, null);
                g.dispose();
                qrImage = resized;
            }

            // 在二维码中间绘制图标
            int iconSize = width / 5;
            int iconX = (width - iconSize) / 2;
            int iconY = (height - iconSize) / 2;

            Graphics2D g2d = qrImage.createGraphics();
            g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

            // 绘制白色圆形背景
            int padding = 4;
            g2d.setColor(Color.WHITE);
            g2d.fillOval(iconX - padding, iconY - padding, iconSize + padding * 2, iconSize + padding * 2);

            // 加载 favicon.ico 作为图标
            BufferedImage faviconImage = loadFavicon();
            if (faviconImage != null) {
                BufferedImage circularIcon = createCircularImage(faviconImage, iconSize);
                g2d.drawImage(circularIcon, iconX, iconY, null);
            } else {
                drawDefaultIcon(g2d, iconX, iconY, iconSize);
            }

            g2d.dispose();

            // 转为 Base64
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            ImageIO.write(qrImage, "PNG", outputStream);
            byte[] imageBytes = outputStream.toByteArray();
            String base64 = Base64.getEncoder().encodeToString(imageBytes);
            return "data:image/png;base64," + base64;
        } catch (Exception e) {
            log.warn("处理二维码图片失败，使用原始数据: {}", e.getMessage());
            String base64 = Base64.getEncoder().encodeToString(qrcodeBytes);
            return "data:image/png;base64," + base64;
        }
    }

    /**
     * 加载 favicon.ico 文件
     * 优先从 classpath 加载（static/favicon.ico 或 classpath 根目录）
     */
    private static BufferedImage loadFavicon() {
        // 1. 优先从 classpath 加载（static/favicon.ico）
        String[] paths = {"static/favicon.ico", "favicon.ico"};
        for (String path : paths) {
            try {
                var is = QrcodeUtils.class.getClassLoader().getResourceAsStream(path);
                if (is != null) {
                    BufferedImage image = ImageIO.read(is);
                    is.close();
                    if (image != null) {
                        log.info("从 {} 加载 favicon.ico 成功，尺寸: {}x{}", path, image.getWidth(), image.getHeight());
                        return image;
                    } else {
                        log.warn("从 {} 加载 favicon.ico 失败: ImageIO.read 返回 null", path);
                    }
                } else {
                    log.debug("classpath:{} 未找到", path);
                }
            } catch (Exception e) {
                log.warn("从 {} 加载 favicon.ico 异常: {}", path, e.getMessage());
            }
        }

        log.warn("favicon.ico 未找到，将使用默认图标");
        return null;
    }

    /**
     * 将图片裁剪为圆形
     */
    private static BufferedImage createCircularImage(BufferedImage source, int size) {
        BufferedImage circular = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2d = circular.createGraphics();

        // 开启抗锯齿
        g2d.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        // 创建圆形裁剪区域
        java.awt.geom.Ellipse2D.Float ellipse = new java.awt.geom.Ellipse2D.Float(0, 0, size, size);
        g2d.setClip(ellipse);

        // 绘制图片
        g2d.drawImage(source, 0, 0, size, size, null);

        g2d.dispose();
        return circular;
    }

    /**
     * 绘制默认图标（绿色圆形 + 白色文字 "微"）
     */
    private static void drawDefaultIcon(Graphics2D g2d, int iconX, int iconY, int iconSize) {
        g2d.setColor(new Color(7, 193, 96));  // 微信绿色
        g2d.fillOval(iconX, iconY, iconSize, iconSize);
        g2d.setColor(Color.WHITE);
        g2d.setFont(new Font("微软雅黑", Font.BOLD, iconSize / 2));
        FontMetrics fm = g2d.getFontMetrics();
        String text = "微";
        int textX = iconX + (iconSize - fm.stringWidth(text)) / 2;
        int textY = iconY + (iconSize + fm.getAscent() - fm.getDescent()) / 2;
        g2d.drawString(text, textX, textY);
    }
}
