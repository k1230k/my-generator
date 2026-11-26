package com.k123.web.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.k123.web.model.entity.Generator;
import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Select;

import java.util.List;

/**
 * @author 31755
 * @description 针对表【generator(代码生成器)】的数据库操作Mapper
 * @createDate 2026-10-21 21:26:52
 * @Entity com.k123.web.model.entity.Generator
 */
@Mapper
public interface GeneratorMapper extends BaseMapper<Generator> {

    //为了将isDeleted = 1的逻辑删除了的数据查出来，用以删除
    @Select("select id, distPath from generator where isDelete = 1")
    List<Generator> listDeletedGenerator();
}




