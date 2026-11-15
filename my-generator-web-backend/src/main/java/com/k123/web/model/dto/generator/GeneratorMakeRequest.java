package com.k123.web.model.dto.generator;

import com.baomidou.mybatisplus.annotation.TableField;
import com.k123.maker.meta.Meta;
import lombok.Data;

import java.io.Serializable;

/**
 * 制作生成器
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@Data
public class GeneratorMakeRequest implements Serializable {


    /**
     * 元数据
     */
    private Meta meta;

    /**
     * 模板文件压缩包
     * （此处定义内层所有文件压缩，而非最外层目录）
     */
    private String zipFilePath;


    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}