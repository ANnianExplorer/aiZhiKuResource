package com.yzh.aizhikuresourcebackend.constant;

import java.util.List;

/**
 * 图片常量
 */
public interface FileConstant {

    // 图片类型
    String JPEG = "jpeg";
    String PNG = "png";
    String JPG = "jpg";
    String WEBP = "webp";
    String GIF = "gif";
    String SVG = "svg";
    String TIFF = "tiff";
    String BMP = "bmp";
    String ICO = "ico";

    // 文件类型
    String PDF = "pdf";
    String DOC = "doc";
    String DOCX = "docx";
    //String XLS = "xls";
    //String XLSX = "xlsx";
    //String PPT = "ppt";
    //String PPTX = "pptx";
    String TXT = "txt";
    String MD = "md";

    // 视频类型
    String MP4 = "mp4";
    String AVI = "avi";
    String MKV = "mkv";
    String MOV = "mov";
    String WMV = "wmv";
    String FLV = "flv";
    String WEBM = "webm";
    String MPG = "mpg";
    String MPEG = "mpeg";

    // 音频类型
    String MP3 = "mp3";
    String WAV = "wav";
    String AAC = "aac";
    String FLAC = "flac";

    // 压缩包类型
    String ZIP = "zip";
    String RAR = "rar";
    String TAR = "tar";
    String GZ = "gz";
    String SEVEN_Z = "7z";


    // 图片类型列表
    List<String> PIC_TYPE_LIST = List.of(JPEG, PNG, JPG, WEBP, GIF, SVG, TIFF, BMP, ICO);
    //List<String> PIC_TYPE_LIST = List.of(JPEG, PNG, JPG, GIF);

    // 文件类型列表
    //List<String> FILE_TYPE_LIST = List.of(PDF, DOC, DOCX, XLS, XLSX, PPT, PPTX, TXT, MD);
    List<String> FILE_TYPE_LIST = List.of(PDF, DOC, DOCX, TXT, MD);
    // 可做缩略图的文件类型
//    List<String> FILE_THUMBNAIL_TYPE_LIST = List.of(PDF, DOC, DOCX, PPT, PPTX);
    List<String> FILE_THUMBNAIL_TYPE_LIST = List.of(PDF, DOC, DOCX);
    // 需要 COS 文档预览接口处理的 Office 格式
//    List<String> OFFICE_TYPE_LIST = List.of(DOC, DOCX, XLS, XLSX, PPT, PPTX);
    List<String> OFFICE_TYPE_LIST = List.of(DOC, DOCX);
    /** 需走 COS CI doc-preview（dstType=html）嵌入预览的格式 */
    List<String> DOC_CI_PREVIEW_TYPE_LIST = List.of(PDF, DOC, DOCX);
    // 视频类型列表
    List<String> VIDEO_TYPE_LIST = List.of(MP4, AVI, MKV, MOV, WMV, FLV, WEBM, MPG, MPEG);

    // 音频类型列表
    List<String> AUDIO_TYPE_LIST = List.of(MP3, WAV, AAC, FLAC);

    // 压缩包类型列表
    List<String> COMPRESS_TYPE_LIST = List.of(ZIP, RAR, TAR, GZ, SEVEN_Z);


}