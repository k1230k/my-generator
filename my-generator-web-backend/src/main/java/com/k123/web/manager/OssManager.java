package com.k123.web.manager;

import com.aliyun.oss.OSSClient;
import com.aliyun.oss.OSSException;
import com.aliyun.oss.model.GetObjectRequest;
import com.aliyun.oss.model.OSSObject;
import com.aliyun.oss.model.PutObjectRequest;
import com.aliyun.oss.model.PutObjectResult;
import com.k123.web.config.OssClientConfig;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStream;

/**
 * Oss 对象存储操作
 * manager可以被service等地方公用的能力类
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@Component
public class OssManager {

    @Resource
    private OssClientConfig ossClientConfig;

    @Resource
    private OSSClient ossClient;

    //复用下载对象
//    private TransferManager transferManager;

//    //bean加载完后执行
//    @PostConstruct
//    public void init() {
//
//        //执行多线程并发下载
//
//        ExecutorService threadPool = Executors.newFixedThreadPool(32);
//        transferManager = new TransferManager(ossClient, threadPool);
//
//    }

    /**
     * 上传对象
     *
     * @param key           唯一键（“完整路径+文件名”）
     * @param localFilePath 本地文件路径
     * @return
     */
    public PutObjectResult putObject(String key, String localFilePath) throws Exception {
        // try-with-resources 自动关闭流
        try (InputStream inputStream = new FileInputStream(localFilePath)) {
            PutObjectRequest putObjectRequest = new PutObjectRequest(ossClientConfig.getBucketName(), key, inputStream);
            return ossClient.putObject(putObjectRequest);
        } catch (OSSException oe) {
            System.out.println("Caught an OSSException, which means your request made it to OSS, "
                    + "but was rejected with an error response for some reason.");
            System.out.println("Error Message:" + oe.getErrorMessage());
            System.out.println("Error Code:" + oe.getErrorCode());
            System.out.println("Request ID:" + oe.getRequestId());
            System.out.println("Host ID:" + oe.getHostId());
            throw oe; // 一定要往上抛！不然controller拿不到异常，以为上传成功
        }
    }


//    /**
//     * 上传对象
//     *
//     * @param key  唯一键
//     * @param file 文件
//     * @return
//     */
//    public PutObjectResult putObject(String key, File file) {
//        PutObjectRequest putObjectRequest = new PutObjectRequest(ossClientConfig.getBucket(), key,
//                file);
//        return ossClient.putObject(putObjectRequest);
//    }

    /**
     * 下载对象
     * 返回的COSObject里有需要的文件流
     * @param key 唯一键
     * @return
     */
    public OSSObject getObject(String key) {
        return ossClient.getObject(ossClientConfig.getBucketName(), key);
    }

    /**
     * 从COS下载文件到本地
     * @param key
     * @param localFilePath
     * @return
     * @throws InterruptedException
     */
    public void download(String key, String localFilePath) throws InterruptedException {
        ossClient.getObject(new GetObjectRequest(ossClientConfig.getBucketName(), key), new File(localFilePath));
    }

}
