package com.k123.web.job;

import cn.hutool.core.util.StrUtil;
import com.k123.web.manager.OssManager;
import com.k123.web.mapper.GeneratorMapper;
import com.k123.web.model.entity.Generator;
import com.xxl.job.core.handler.annotation.XxlJob;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.List;
import java.util.stream.Collectors;

/**
 * 示例任务
 *
 * 开发步骤：
 *      1、任务开发：在Spring Bean实例中，开发Job方法；
 *      2、注解配置：为Job方法添加注解 "@XxlJob(value="自定义jobhandler名称", init = "JobHandler初始化方法", destroy = "JobHandler销毁方法")"，注解value值对应的是调度中心新建任务的JobHandler属性的值。
 *      3、执行日志：需要通过 "XxlJobHelper.log" 打印执行日志；
 *      4、任务结果：默认任务结果为 "成功" 状态，不需要主动设置；如有诉求，比如设置任务结果为失败，可以通过 "XxlJobHelper.handleFail/handleSuccess" 自主设置任务结果；
 *
 * @author xuxueli 2019-12-11 21:52:51
 */
@Slf4j
@Component
public class ClearOssJobHandler {

    @Resource
    private OssManager ossManager;

    @Resource
    private GeneratorMapper generatorMapper;

    /**
     * 每天执行
     * @throws Exception
     */
    @XxlJob("clearOssJobHandler")
    public void clearOssJobHandler() throws Exception {
        log.info("clearOssJobHandler start");
        //需求1：定期清理无用文件
        //需求2：每天清理所有无用的文件，包括用户上传的模板制作文件（generator_make_template）、
        //已删除的代码生成器对应的产物包文件（generator_dist）。

        //1、删除 仅在制作代码生成器时有用的模板文件
        ossManager.deleteDir("generator_make_template/");

        //2、删除 被删了的代码生成器对应的存在于OSS的代码生成器产物包文件
        List<Generator> generatorList = generatorMapper.listDeletedGenerator();
        List<String> distPathList = generatorList.stream()
                .map(Generator::getDistPath)
                .filter(StrUtil::isNotBlank)
                .map(distPath -> {return distPath.substring(1);})
                .collect(Collectors.toList());
        //collect:<R> R collect(
        //    Supplier<R> supplier,无参，返回一个值（造容器）
        //    BiConsumer<R, ? super T> accumulator,两个参，第一个容器，第二个流元素（放入东西）
        //    BiConsumer<R, R> combiner，两个参，把第二个容器里元素合并到第一个里。（合并容器）
        //);
        ossManager.deleteObjects(distPathList);

        log.info("clearOssJobHandler end");
    }

}
