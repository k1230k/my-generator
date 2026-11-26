package com.k123.web.model.dto.generator;

import com.baomidou.mybatisplus.annotation.TableField;
import lombok.Data;

import java.io.Serializable;

/**
 * 缓存生成器
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@Data
public class GeneratorCacheRequest implements Serializable {


    /**
     * id
     */
    private Long id;


    @TableField(exist = false)
    private static final long serialVersionUID = 1L;
}