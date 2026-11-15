package com.k123.maker.generator.file;

import cn.hutool.core.io.FileUtil;
import freemarker.cache.ClassTemplateLoader;
import freemarker.template.Configuration;
import freemarker.template.Template;
import freemarker.template.TemplateException;

import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.io.Writer;

/**
 * 动态代码生成器
 */
public class DynamicFileGenerator {

    /**
     * 使用相对路径生成文件
     * @param relativeInputPath
     * @param outputPath
     * @param model
     * @throws IOException
     * @throws TemplateException
     */
    public static void doGenerate(String relativeInputPath, String outputPath, Object model) throws IOException, TemplateException {
        // new 出 Configuration 对象，参数为 FreeMarker 版本号
        Configuration configuration = new Configuration(Configuration.VERSION_2_3_32);

        //获取模板文件所属包和模板名称
        //如/templates/java/model / DataModel.java.ftl最后一个/前面为基础包路径，后面是模板文件名
        int lastSplitIndex = relativeInputPath.lastIndexOf("/");
        String basePackagePath = relativeInputPath.substring(0, lastSplitIndex);
        String templateName = relativeInputPath.substring(lastSplitIndex + 1);
        //除了绝对路径外，freemaker支持的另一种文件加载方式：类加载器
        // 参数1：资源加载的基准类，以这个类所在ClassLoader去读取资源，并以他包路径为参考基准
        // 参数2：相对基准类的**子包路径（目录路径，用 `/` 分隔，不是 `.`）**
        //若/开头，则以classPath根路径为开头拼接
        ClassTemplateLoader templateLoader = new ClassTemplateLoader(DynamicFileGenerator.class, basePackagePath);
        configuration.setTemplateLoader(templateLoader);


        // 设置模板文件使用的字符集
        configuration.setDefaultEncoding("utf-8");
        // 设置数字格式，避免科学计数法
        configuration.setNumberFormat("0.######");

        //使用这个Configuration配置对象来获取模板对象（传入文件名）（文件路径等已经在上方配置了）
        Template template = configuration.getTemplate(templateName);

        if(!FileUtil.exist(outputPath)) {
            FileUtil.touch(outputPath);
        }
        //字符接收者Writer，可以有不同的作用的Writer，可以与freemaker解耦
        Writer out = new FileWriter(outputPath);

        template.process(model, out);

        out.close();
    }

    /**
     *
     * @param inputPath 模板文件输入路径（绝对
     * @param outputPath 输出路径
     * @param model 数据模型
     * @throws IOException
     * @throws TemplateException
     */
    //后面`maker` 打成 jar 包，作为 backend 的依赖之后，
    // **模板文件不再是磁盘上独立的文件夹 / 文件，
    // 而是被塞进了 my-generator-maker.jar 里面，变成了 jar 内部资源，
    // 不再是操作系统能直接用 File 访问的路径**。
    //因此改造为上面doGenerate的版本
    public static void doGenerateByPath(String inputPath, String outputPath, Object model) throws IOException, TemplateException {
        // new 出 Configuration 对象，参数为 FreeMarker 版本号
        Configuration configuration = new Configuration(Configuration.VERSION_2_3_32);

        File templateDir = new File(inputPath).getParentFile();
        // 指定模板文件所在的目录
        configuration.setDirectoryForTemplateLoading(templateDir);
        // 设置模板文件使用的字符集
        configuration.setDefaultEncoding("utf-8");
        // 设置数字格式，避免科学计数法
        configuration.setNumberFormat("0.######");
        //先获取这个模板文件的名字，创建模板对象，加载指定模板文件
        String templateName = new File(inputPath).getName();
        //使用这个Configuration配置对象来获取模板对象（传入文件名）（文件路径等已经在上方配置了）
        Template template = configuration.getTemplate(templateName);

        if(!FileUtil.exist(outputPath)) {
            FileUtil.touch(outputPath);
        }
        //字符接收者Writer，可以有不同的作用的Writer，可以与freemaker解耦
        Writer out = new FileWriter(outputPath);

        template.process(model, out);

        out.close();
    }
}
