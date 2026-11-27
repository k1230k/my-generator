package com.k123.web.controller;

import cn.hutool.core.codec.Base64Encoder;
import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.RandomUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.core.util.ZipUtil;
import cn.hutool.json.JSONUtil;
import com.aliyun.oss.model.OSSObject;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.k123.maker.generator.main.GenerateTemplate;
import com.k123.maker.generator.main.ZipGenerator;
import com.k123.maker.meta.Meta;
import com.k123.maker.meta.MetaValidator;
import com.k123.web.annotation.AuthCheck;
import com.k123.web.common.BaseResponse;
import com.k123.web.common.DeleteRequest;
import com.k123.web.common.ErrorCode;
import com.k123.web.common.ResultUtils;
import com.k123.web.constant.UserConstant;
import com.k123.web.exception.BusinessException;
import com.k123.web.exception.ThrowUtils;
import com.k123.web.manager.CacheManager;
import com.k123.web.manager.CosManager;
import com.k123.web.manager.OssManager;
import com.k123.web.model.dto.generator.*;
import com.k123.web.model.entity.Generator;
import com.k123.web.model.entity.User;
import com.k123.web.model.vo.GeneratorVO;
import com.k123.web.service.GeneratorService;
import com.k123.web.service.UserService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.BeanUtils;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.servlet.ServletOutputStream;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;
import java.io.*;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.nio.file.attribute.PosixFilePermission;
import java.nio.file.attribute.PosixFilePermissions;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * 生成器接口
 *
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@RestController
@RequestMapping("/generator")
@Slf4j
public class GeneratorController {

    @Resource
    private GeneratorService generatorService;

    @Resource
    private UserService userService;

    @Resource
    private CosManager cosManager;

    @Resource
    private OssManager ossManager;

    @Resource
    private CacheManager cacheManager;

    // region 增删改查

    /**
     * 创建
     *
     * @param generatorAddRequest
     * @param request
     * @return
     */
    @PostMapping("/add")
    public BaseResponse<Long> addGenerator(@RequestBody GeneratorAddRequest generatorAddRequest, HttpServletRequest request) {
        if (generatorAddRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Generator generator = new Generator();
        BeanUtils.copyProperties(generatorAddRequest, generator);
        //参数类型转换
        List<String> tags = generatorAddRequest.getTags();
        generator.setTags(JSONUtil.toJsonStr(tags));
        //要存入数据库还需要重新转json
        Meta.FileConfig fileConfig = generatorAddRequest.getFileConfig();
        generator.setFileConfig(JSONUtil.toJsonStr(fileConfig));
        Meta.ModelConfig modelConfig = generatorAddRequest.getModelConfig();
        generator.setModelConfig(JSONUtil.toJsonStr(modelConfig));

        generatorService.validGenerator(generator, true);
        User loginUser = userService.getLoginUser(request);
        generator.setUserId(loginUser.getId());
        generator.setStatus(0);
        boolean result = generatorService.save(generator);
        ThrowUtils.throwIf(!result, ErrorCode.OPERATION_ERROR);
        long newGeneratorId = generator.getId();

        //删除整页缓存
        cacheManager.deleteByPrefix("generator:page:");

        return ResultUtils.success(newGeneratorId);
    }

    /**
     * 删除
     *
     * @param deleteRequest
     * @param request
     * @return
     */
    @PostMapping("/delete")
    public BaseResponse<Boolean> deleteGenerator(@RequestBody DeleteRequest deleteRequest, HttpServletRequest request) {
        if (deleteRequest == null || deleteRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User user = userService.getLoginUser(request);
        long id = deleteRequest.getId();
        // 判断是否存在
        Generator oldGenerator = generatorService.getById(id);
        ThrowUtils.throwIf(oldGenerator == null, ErrorCode.NOT_FOUND_ERROR);
        // 仅本人或管理员可删除
        if (!oldGenerator.getUserId().equals(user.getId()) && !userService.isAdmin(request)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
        boolean b = generatorService.removeById(id);

        //删除整页缓存
        cacheManager.deleteByPrefix("generator:page:");
        return ResultUtils.success(b);
    }

    /**
     * 更新（仅管理员）
     *
     * @param generatorUpdateRequest
     * @return
     */
    @PostMapping("/update")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Boolean> updateGenerator(@RequestBody GeneratorUpdateRequest generatorUpdateRequest) {
        if (generatorUpdateRequest == null || generatorUpdateRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Generator generator = new Generator();
        BeanUtils.copyProperties(generatorUpdateRequest, generator);
        List<String> tags = generatorUpdateRequest.getTags();
        generator.setTags(JSONUtil.toJsonStr(tags));

        Meta.FileConfig fileConfig = generatorUpdateRequest.getFileConfig();
        //要存入数据库还需要重新转json
        generator.setFileConfig(JSONUtil.toJsonStr(fileConfig));

        Meta.ModelConfig modelConfig = generatorUpdateRequest.getModelConfig();
        generator.setModelConfig(JSONUtil.toJsonStr(modelConfig));

        // 参数校验
        generatorService.validGenerator(generator, false);
        long id = generatorUpdateRequest.getId();
        // 判断是否存在
        Generator oldGenerator = generatorService.getById(id);
        ThrowUtils.throwIf(oldGenerator == null, ErrorCode.NOT_FOUND_ERROR);
        boolean result = generatorService.updateById(generator);

        //删除整页缓存
        cacheManager.deleteByPrefix("generator:page:");
        return ResultUtils.success(result);
    }

    /**
     * 根据 id 获取
     *
     * @param id
     * @return
     */
    @GetMapping("/get/vo")
    public BaseResponse<GeneratorVO> getGeneratorVOById(long id, HttpServletRequest request) {
        if (id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        //获取所有字段的、但不想返回所有，封装getGeneratorVO来进行转换即可
        Generator generator = generatorService.getById(id);
        if (generator == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
        }
        return ResultUtils.success(generatorService.getGeneratorVO(generator, request));
    }

    /**
     * 分页获取完整信息列表（仅管理员）
     *
     * @param generatorQueryRequest
     * @return
     */
    @PostMapping("/list/page")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public BaseResponse<Page<Generator>> listGeneratorByPage(@RequestBody GeneratorQueryRequest generatorQueryRequest) {
        long current = generatorQueryRequest.getCurrent();
        long size = generatorQueryRequest.getPageSize();
        Page<Generator> generatorPage = generatorService.page(new Page<>(current, size),
                generatorService.getQueryWrapper(generatorQueryRequest));
        return ResultUtils.success(generatorPage);
    }

    /**
     * 分页获取VO列表
     *
     * @param generatorQueryRequest
     * @param request
     * @return
     */
    @PostMapping("/list/page/vo")
    public BaseResponse<Page<GeneratorVO>> listGeneratorVOByPage(@RequestBody GeneratorQueryRequest generatorQueryRequest,
                                                                 HttpServletRequest request) {
        long current = generatorQueryRequest.getCurrent();
        long size = generatorQueryRequest.getPageSize();
        // 限制爬虫（一次查到的数量被限制）
        ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR);
        Page<Generator> generatorPage = generatorService.page(new Page<>(current, size),
                generatorService.getQueryWrapper(generatorQueryRequest));
        return ResultUtils.success(generatorService.getGeneratorVOPage(generatorPage, request));
    }

    /**
     * 快速分页获取列表（封装类）
     *
     * @param generatorQueryRequest
     * @param request
     * @return
     */
    @PostMapping("/list/page/vo/fast")
    public BaseResponse<Page<GeneratorVO>> listGeneratorVOByPageFast(@RequestBody GeneratorQueryRequest generatorQueryRequest, HttpServletRequest request) {
        long current = generatorQueryRequest.getCurrent();
        long size = generatorQueryRequest.getPageSize();
        // 限制爬虫
        ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR);

        //优先从缓存中读取
        String cacheKey = getPageCacheKey(generatorQueryRequest);
        Object cacheValue = null;
        try {
            cacheValue = cacheManager.get(cacheKey);
        } catch (RedisConnectionFailureException e) {
            // redis 不可用，缓存失效，标记为空，直接走db
            log.warn("Redis连接失败，跳过缓存，直接查询数据库", e);
        }
        if (cacheValue != null){
            //TypeReference<>泛型目标类型标记，用于明确拿什么类型接收
            //如果直接传Page.class，会不知道里面内容是GeneratorVO而使用LinkedHashMap万能兜底

            //Page<GeneratorVO> generatorVOPage = (Page<GeneratorVO>)cacheValue;
            return ResultUtils.success((Page<GeneratorVO>)cacheValue);
        }

//        Page<Generator> generatorPage = generatorService.page(new Page<>(current, size),
//        generatorService.getQueryWrapper(generatorQueryRequest));
//        Page<GeneratorVO> generatorVOPage = generatorService.getGeneratorVOPage(generatorPage, request);
//        //减少传输的内容，加快相应速度
//        generatorVOPage.getRecords().forEach(generatorVO -> {
//            generatorVO.setFileConfig(null);
//            generatorVO.setModelConfig(null);
//        });
//        return ResultUtils.success(generatorVOPage);
        QueryWrapper<Generator> queryWrapper = generatorService.getQueryWrapper(generatorQueryRequest);
        queryWrapper.select("id","name","description","tags","picture","status","userId","createTime","updateTime");
        Page<Generator> generatorPage = generatorService.page(new Page<>(current, size), queryWrapper);
        Page<GeneratorVO> generatorVOPage = generatorService.getGeneratorVOPage(generatorPage, request);

//        //写入缓存
        cacheManager.put(cacheKey, generatorVOPage);

        return ResultUtils.success(generatorVOPage);
    }

//    /**
//     * 快速分页获取列表（封装类）
//     *
//     * @param generatorQueryRequest
//     * @param request
//     * @return
//     */
//    @PostMapping("/list/page/vo/fast")
//    public BaseResponse<Page<GeneratorVO>> listGeneratorVOByPageFast(@RequestBody GeneratorQueryRequest generatorQueryRequest,
//                                                                     HttpServletRequest request) {
//        long current = generatorQueryRequest.getCurrent();
//        long size = generatorQueryRequest.getPageSize();
//        // 优先从缓存读取
//        String cacheKey = getPageCacheKey(generatorQueryRequest);
//        ValueOperations<String, String> valueOperations = stringRedisTemplate.opsForValue();
//        String cacheValue = valueOperations.get(cacheKey);
//        if (StrUtil.isNotBlank(cacheValue)) {
//            Page<GeneratorVO> generatorVOPage = JSONUtil.toBean(cacheValue,
//                    new TypeReference<Page<GeneratorVO>>() {
//                    },
//                    false);
//            return ResultUtils.success(generatorVOPage);
//        }
//
//        // 限制爬虫
//        ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR);
//        Page<Generator> generatorPage = generatorService.page(new Page<>(current, size),
//                generatorService.getQueryWrapper(generatorQueryRequest));
//        Page<GeneratorVO> generatorVOPage = generatorService.getGeneratorVOPage(generatorPage, request);
//        generatorVOPage.getRecords().forEach(generatorVO -> {
//            generatorVO.setFileConfig(null);
//            generatorVO.setModelConfig(null);
//        });
//
//        // 写入缓存
//        valueOperations.set(cacheKey, JSONUtil.toJsonStr(generatorVOPage), 100, TimeUnit.MINUTES);
//        return ResultUtils.success(generatorVOPage);
//    }



    /**
     * 分页获取当前用户创建的资源列表
     *
     * @param generatorQueryRequest
     * @param request
     * @return
     */
    @PostMapping("/my/list/page/vo")
    public BaseResponse<Page<GeneratorVO>> listMyGeneratorVOByPage(@RequestBody GeneratorQueryRequest generatorQueryRequest,
                                                                   HttpServletRequest request) {
        if (generatorQueryRequest == null) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        generatorQueryRequest.setUserId(loginUser.getId());
        long current = generatorQueryRequest.getCurrent();
        long size = generatorQueryRequest.getPageSize();
        // 限制爬虫
        ThrowUtils.throwIf(size > 20, ErrorCode.PARAMS_ERROR);
        Page<Generator> generatorPage = generatorService.page(new Page<>(current, size),
                generatorService.getQueryWrapper(generatorQueryRequest));
        return ResultUtils.success(generatorService.getGeneratorVOPage(generatorPage, request));
    }

    // endregion

    /**
     * 编辑（用户）
     *
     * @param generatorEditRequest
     * @param request
     * @return
     */
    @PostMapping("/edit")
    public BaseResponse<Boolean> editGenerator(@RequestBody GeneratorEditRequest generatorEditRequest, HttpServletRequest request) {
        if (generatorEditRequest == null || generatorEditRequest.getId() <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        Generator generator = new Generator();
        BeanUtils.copyProperties(generatorEditRequest, generator);
        List<String> tags = generatorEditRequest.getTags();
        generator.setTags(JSONUtil.toJsonStr(tags));

        Meta.FileConfig fileConfig = generatorEditRequest.getFileConfig();
        //要存入数据库还需要重新转json
        generator.setFileConfig(JSONUtil.toJsonStr(fileConfig));

        Meta.ModelConfig modelConfig = generatorEditRequest.getModelConfig();
        generator.setModelConfig(JSONUtil.toJsonStr(modelConfig));

        // 参数校验
        generatorService.validGenerator(generator, false);
        User loginUser = userService.getLoginUser(request);
        long id = generatorEditRequest.getId();
        // 判断是否存在
        Generator oldGenerator = generatorService.getById(id);
        ThrowUtils.throwIf(oldGenerator == null, ErrorCode.NOT_FOUND_ERROR);
        // 仅本人或管理员可编辑
        if (!oldGenerator.getUserId().equals(loginUser.getId()) && !userService.isAdmin(loginUser)) {
            throw new BusinessException(ErrorCode.NO_AUTH_ERROR);
        }
        boolean result = generatorService.updateById(generator);
        //删除缓存
        cacheManager.deleteByPrefix("generator:page:");
        return ResultUtils.success(result);
    }

    /**
     * 根据 id 下载
     *
     * @param id
     * @return
     */
    @GetMapping("/download")
    public void downloadGeneratorById(long id, HttpServletRequest request, HttpServletResponse response) throws IOException {
        if (id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }
        User loginUser = userService.getLoginUser(request);
        Generator generator = generatorService.getById(id);
        if (generator == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
        }

        String distPath = generator.getDistPath();
        if (StrUtil.isBlank(distPath)) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "产物包不存在");
        }

        // 追踪事件
        log.info("用户 {} 下载了 {}", loginUser, distPath);

        // 设置响应头
        response.setContentType("application/octet-stream;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=" + distPath);

        //先看看要下载的生成器是否存在于缓存
        String zipFilePath = getCacheFilePath(id, distPath);
        if (FileUtil.exist(zipFilePath)){
            log.info("使用了生成器本地缓存");
            Files.copy(Paths.get(zipFilePath), response.getOutputStream());
            return;
        }



        //有了生成器信息后真正负责去OSS下载的代码
//        COSObjectInputStream cosObjectInput = null;
        InputStream inputStream = null;
        ByteArrayOutputStream byteArrayOutputStream = null;
        OSSObject ossObject = null;
        try {
            //COS版
//            COSObject cosObject = cosManager.getObject(distPath);
//            cosObjectInput = cosObject.getObjectContent();
//            // 处理下载到的流
//            byte[] bytes = IOUtils.toByteArray(cosObjectInput);
//
//            // 写入响应
//            response.getOutputStream().write(bytes);
//            response.getOutputStream().flush();
//----------------------------------------------------------------------------------------------
//            //OSS版
//            OSSObject ossObject = ossManager.getObject(distPath);
//            inputStream = ossObject.getObjectContent();
//            byteArrayOutputStream = new ByteArrayOutputStream();
//
//            // 获取最终的字节数组。
//            byte[] bytes = IOUtils.toByteArray(inputStream);
//
//              // 写入响应
//            response.getOutputStream().write(bytes);
//            response.getOutputStream().flush();
//---------------------------------------------------------------------------------
            //OSS版（分批
            log.info("没有使用生成器本地缓存");
            ossObject = ossManager.getObject(distPath);
            inputStream = ossObject.getObjectContent();
            ServletOutputStream outputStream = null;

// 读取文件内容到字节数组。
            outputStream = response.getOutputStream();
            byte[] readBuffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = inputStream.read(readBuffer)) != -1) {
                outputStream.write(readBuffer, 0, bytesRead);
            }
            outputStream.flush();

        } catch (Exception e) {
            log.error("file download error, distPath = " + distPath, e);
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "下载失败");
        } finally {
//            if (cosObjectInput != null) {
//                cosObjectInput.close();
//            }
            if (inputStream != null) {
                inputStream.close();
            }
            if (byteArrayOutputStream != null) {
                byteArrayOutputStream.close();
            }
            if (ossObject != null) {
                try {
                    ossObject.close();
                } catch (IOException ex) {
                    log.error("close ossObject error", ex);
                }
            }
        }
    }


    /**
     * 使用代码生成器
     *
     * @param generatorUseRequest
     * @param request
     * @param response
     * @throws IOException
     */
    @PostMapping("/use")
    public void useGenerator(@RequestBody GeneratorUseRequest generatorUseRequest, HttpServletRequest request, HttpServletResponse response) throws IOException {

        //此处的datamodel在前端获取的形式：

        //前端表单会把数据整合到一个{}里，
        // 分组了的在这个{}里是groupkey：{每个字段：输入的值}
        // 未分组的是字段：输入的值
        //最终效果：
        // form.getFieldsValue() 拿到的整体结果
        // {
        //   // 👉 未分组：直接 key = fieldName
        //   basePackage: "com.k123",
        //
        //   // 👉 分组的：key = groupKey，它的值又是一个对象，内部放本组所有字段
        //   post: {
        //     needPost: true,
        //     postTitle: "帖子模板"
        //   }
        // }
        //因此使用一个Map接收比较合适

        //1、获取用户输入的请求参数
        Long generatorId = generatorUseRequest.getId();
        Map<String, Object> dataModel = generatorUseRequest.getDataModel();

        //2、验证登录(getLoginUser中就有未登录的处理)
        User loginUser = userService.getLoginUser(request);
        log.info("userId = {} 使用了生成器id = {}", loginUser.getId(), generatorId);

        //3、从对象存储下载生成器的压缩包
        Generator generator = generatorService.getById(generatorId);
        if (generator == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
        }

        String distPath = generator.getDistPath();
        if (StrUtil.isBlank(distPath)) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "产物包不存在");
        }

        //构建独立的工作空间
        String projectPath = System.getProperty("user.dir");
        //当前工作空间目录
        String tempDirPath = String.format("%s/.temp/use/%s", projectPath, generatorId);
        //从COS下载到的压缩包要存放的路径，解压也在此处
        //直接带上压缩包名了，因为是要把流直接放进去的
        String zipFilePath = tempDirPath + "/dist.zip";

        if (!FileUtil.exist(zipFilePath)) {
            FileUtil.touch(zipFilePath);
        }
        try {
//            cosManager.download(distPath, zipFilePath);
            ossManager.download(distPath, zipFilePath);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "生成器下载失败");
        }
        //解压压缩包，得到脚本文件（自动在同目录下解压）
        File unzipDistDir = ZipUtil.unzip(zipFilePath);

        //4、将用户输入的参数写入json
        //用户输入的参数会被放在
        String dataModelFilePath = tempDirPath + "/dataModel.json";
        String jsonStr = JSONUtil.toJsonStr(dataModel);
        FileUtil.writeUtf8String(jsonStr, dataModelFilePath);

        //5、执行脚本
        //5.1、遍历寻找脚本文件generator
        File scriptFile = FileUtil.loopFiles(unzipDistDir, 2, null)
                .stream()
                .filter(
                        file -> {
                            //此处调用脚本，在windows中使调用.bat里的命令来运行的
                            //但linux、mac等是直接执行generator，不用.bat
                            //TODO linux、mac去掉此处的.bat即可
                            return file.isFile() && "generator.bat".equals(file.getName());
                        }
                ).findFirst()//如果有值返回这个值，如果没有则抛参数这个异常
                .orElseThrow(RuntimeException::new);

        //5.2、为脚本增加可执行权限(适配linux、mac操作系统)
        // 等价 chmod 777
        try {
            Set<PosixFilePermission> permissions = PosixFilePermissions.fromString("rwxrwxrwx");
            Files.setPosixFilePermissions(scriptFile.toPath(), permissions);
        } catch (Exception e) {
            throw new RuntimeException(e);
        }

        // 构造命令
        File scriptDir = scriptFile.getParentFile();
// 注意，如果是 mac / linux 系统，要用 "./generator"
        //TODO linux、mac系统去掉此处的replace，直接用绝对路径
        String scriptAbsolutePath = scriptFile.getAbsolutePath().replace("\\", "/");
        String[] commands = new String[]{scriptAbsolutePath, "json-generate", "--file=" + dataModelFilePath};

// 这里一定要拆分！
        ProcessBuilder processBuilder = new ProcessBuilder(commands);
        processBuilder.directory(scriptDir);

        try {
            Process process = processBuilder.start();

            // 读取命令的输出
            InputStream inputStream = process.getInputStream();
            BufferedReader reader = new BufferedReader(new InputStreamReader(inputStream));
            String line;
            while ((line = reader.readLine()) != null) {
                System.out.println(line);
            }

            // 等待命令执行完成
            int exitCode = process.waitFor();
            System.out.println("命令执行结束，退出码：" + exitCode);
        } catch (Exception e) {
            e.printStackTrace();
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "执行生成器脚本错误");
        }


        //6、压缩得到的生成结果，返回给前端
        //默认生成的路径就是当前运行的这个生成器根目录下generated
        //6.1、压缩产物
        String generatedPath = scriptDir + "/generated";
        String resultPath = tempDirPath + "/result.zip";
        File resultFile = ZipUtil.zip(generatedPath, resultPath);

        //6.2、设置响应头
        response.setContentType("application/octet-stream;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=" + resultFile.getName());
        //6.3、写入响应(下面注释掉的是直接是流转二进制写入的写法）
//        response.getOutputStream().write(bytes);
//        response.getOutputStream().flush();
        //此处直接是文件，可以用Files.copy可以直接把文件变流入response
        Files.copy(resultFile.toPath(), response.getOutputStream());

        //为了防止多次调用，导致出现问题（如解压非覆盖而是直接添加）
        //会有新老数据共存在工作目录的风险，因此需要清理
        //7、清理文件（此处默认JVM全局共享线程池，CPU密集型设计[开的任务少]
        //不适合放阻塞IO任务）
        CompletableFuture.runAsync(
                () -> {
                    FileUtil.del(tempDirPath);
                }
        );
        //CPU 密集：`new ArrayBlockingQueue<>(20)` 小队列，满了就拒绝
        //IO 密集（短请求）：`new SynchronousQueue<>()`，按需扩容线程
    }


    /**
     * 制作代码生成器
     *
     * @param generatorMakeRequest
     * @param request
     * @param response
     * @throws IOException
     */
    @PostMapping("/make")
    public void makeGenerator(@RequestBody GeneratorMakeRequest generatorMakeRequest, HttpServletRequest request, HttpServletResponse response) throws IOException {
        Meta meta = generatorMakeRequest.getMeta();
        String zipFilePath = generatorMakeRequest.getZipFilePath();

        //1）验证登录(getLoginUser中就有未登录的处理)
        User loginUser = userService.getLoginUser(request);
        log.info("用户id {}，在线制作生成器", loginUser.getId());

        //2）创建独立工作空间，下载模板压缩包到本地
        String projectPath = System.getProperty("user.dir");
        String id = IdUtil.getSnowflakeNextId() + RandomUtil.randomString(6);
        String tempDirPath = String.format("%s/.temp/make/%s", projectPath, id);
        String localZipFilePath = tempDirPath + "/project.zip";
        if (!FileUtil.exist(localZipFilePath)) {
            FileUtil.touch(localZipFilePath);
        }

        try {
//            cosManager.download(zipFilePath, localZipFilePath);
            ossManager.download(zipFilePath, localZipFilePath);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "模板文件压缩包下载失败");
        }

        //3）解压，得到项目模板文件
        File unzipDisDir = ZipUtil.unzip(localZipFilePath);

        //4）构造 meta对象和 生成器的输出路径
        //先得到模板文件路径
        String sourceRootPath = unzipDisDir.getAbsolutePath();
        meta.getFileConfig().setSourceRootPath(sourceRootPath);
        //由于这里构建meta没有用metaManager，因此值的校验需要自己调用
        MetaValidator.doValidAndFill(meta);
        String outputPath = tempDirPath + "/generated/" + meta.getName();

        //5）调用maker中的方法制作生成器
        GenerateTemplate generateTemplate = new ZipGenerator();
        try {
            generateTemplate.doGenerate(meta, outputPath);
        } catch (Exception e) {
            e.printStackTrace();
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "制作失败");
        }

        //6）下载制作好的生成器压缩包
        String suffix = "-dist.zip";
        String zipFileName = meta.getName() + suffix;
        //生成器压缩包的绝对路径
        String distZipFilePath = outputPath + suffix;

        response.setContentType("application/octet-stream;charset=UTF-8");
        response.setHeader("Content-Disposition", "attachment; filename=" + zipFileName);
        //写入响应(下面注释掉的是直接是流转二进制写入的写法）
//        response.getOutputStream().write(bytes);
//        response.getOutputStream().flush();
        //此处直接是文件，可以用Files.copy可以直接把文件变流入response
        Files.copy(Paths.get(distZipFilePath), response.getOutputStream());

        //为了防止多次调用，导致出现问题（如解压非覆盖而是直接添加）
        //会有新老数据共存在工作目录的风险，因此需要清理
        //7）清理文件（此处默认JVM全局共享线程池，CPU密集型设计[开的任务少]
        //不适合放阻塞IO任务）
        CompletableFuture.runAsync(
                () -> {
                    FileUtil.del(tempDirPath);
                }
        );
    }

    /**
     * 由于读多写少
     * 手动缓存代码生成器
     *
     * @param generatorCacheRequest
     * @param request
     * @param response
     * @throws IOException
     */
    @PostMapping("/cache")
    @AuthCheck(mustRole = UserConstant.ADMIN_ROLE)
    public void cacheGenerator(@RequestBody GeneratorCacheRequest generatorCacheRequest, HttpServletRequest request, HttpServletResponse response) throws IOException {
        Long id = null;
        if (generatorCacheRequest == null || (id = generatorCacheRequest.getId()) == null || id <= 0) {
            throw new BusinessException(ErrorCode.PARAMS_ERROR);
        }

        User loginUser = userService.getLoginUser(request);
        Generator generator = generatorService.getById(id);
        if (generator == null) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR);
        }

        String distPath = generator.getDistPath();
        if (StrUtil.isBlank(distPath)) {
            throw new BusinessException(ErrorCode.NOT_FOUND_ERROR, "产物包不存在");
        }

        String zipFilePath = getCacheFilePath(id, distPath);

        try {
//            cosManager.download(distPath, zipFilePath);
            ossManager.download(distPath, zipFilePath);
        } catch (Exception e) {
            throw new BusinessException(ErrorCode.SYSTEM_ERROR, "生成器下载失败");
        }

        // 追踪事件
        log.info("用户 {} 下载了 {}", loginUser, distPath);
    }

    /**
     * 获取缓存文件路径
     *
     * @param id
     * @param distPath
     * @return
     */
    public String getCacheFilePath(long id, String distPath) {
        //构建工作目录cache
        String projectPath = System.getProperty("user.dir");
        String tempDirPath = String.format("%s/.temp/cache/%s", projectPath, id);
        String zipFilePath = String.format("%s/%s", tempDirPath, distPath);
        return zipFilePath;
    }

    /**
     * 获取分页缓存 key
     * @param generatorQueryRequest
     * @return
     */
    public static String getPageCacheKey(GeneratorQueryRequest generatorQueryRequest) {
        String jsonStr = JSONUtil.toJsonStr(generatorQueryRequest);
        String base64 = Base64Encoder.encode(jsonStr);
        String key = "generator:page:" + base64;
        return key;
    }

}