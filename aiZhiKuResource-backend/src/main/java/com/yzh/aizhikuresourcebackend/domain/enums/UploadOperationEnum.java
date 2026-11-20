package com.yzh.aizhikuresourcebackend.domain.enums;

import lombok.Getter;

/**
 * 上传准入操作类型。
 *
 * <p>同一 userId + requestId 只允许绑定一次“操作 + 目标 + 文件指纹”，
 * 与操作类型一起持久化到 resource_admission_request。
 *
 * @author yzh
 * @since 2026/11/20
 */
@Getter
public enum UploadOperationEnum {

    /** 首次文件上传。 */
    FILE("FILE", "文件上传"),

    /** 图片 URL 导入。 */
    URL("URL", "URL 导入"),

    /** 批量抓图逐张上传（每个子项独立请求 ID）。 */
    BATCH_ITEM("BATCH_ITEM", "批量逐张"),

    /** 替换已有资源的文件。 */
    REPLACE("REPLACE", "替换文件"),

    /** 编辑资源把可见性改为 shared。 */
    EDIT_TO_SHARED("EDIT_TO_SHARED", "编辑转公开"),

    /** 领取上传凭证（只做频控，不扣份数）。 */
    CREDENTIAL("CREDENTIAL", "上传凭证");

    private final String value;

    private final String text;

    UploadOperationEnum(String value, String text) {
        this.value = value;
        this.text = text;
    }
}
