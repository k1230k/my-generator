package com.k123.maker.meta;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.io.Serializable;
import java.util.List;

@NoArgsConstructor
@Data
public class Meta implements Serializable {

    private String name;
    private String description;
    private String basePackage;
    private String version;
    private String author;
    private String createTime;
    private FileConfig fileConfig;
    private ModelConfig modelConfig;
    //版本号，用于判断当前这个类和当初序列化存放的对象是不是同一个版本，防止出错
    //固定版本号，使类字段增删后，旧缓存还能兼容（不然JVM自动生成的ID会变）
    private static final long serialVersionUID = 1L;

    //下面这些类只给外部类使用，属于外部类的子结构所以用静态内部类
    @NoArgsConstructor
    @Data
    public static class FileConfig implements Serializable {
        private String inputRootPath;
        private String outputRootPath;
        private String sourceRootPath;
        private String type;
        private List<FileInfo> files;
        private static final long serialVersionUID = 1L;

        @NoArgsConstructor
        @Data
        public static class FileInfo implements Serializable {
            private String inputPath;
            private String outputPath;
            private String type;
            private String generateType;
            private String groupKey;
            private String groupName;
            private Object condition;
            private List<FileInfo> files;
            private static final long serialVersionUID = 1L;
        }
    }

    @NoArgsConstructor
    @Data
    public static class ModelConfig implements Serializable {
        private List<ModelInfo> models;
        private static final long serialVersionUID = 1L;

        @NoArgsConstructor
        @Data
        public static class ModelInfo implements Serializable {
            private String fieldName;
            private String type;
            private String description;
            private Object defaultValue;
            private String abbr;
            private String groupKey;
            private String groupName;
            private List<ModelInfo> models;
            private String condition;
            private String allArgsStr;
            private static final long serialVersionUID = 1L;
        }
    }
}
