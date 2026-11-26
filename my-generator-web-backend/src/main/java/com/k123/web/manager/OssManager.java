package com.k123.web.manager;

import cn.hutool.core.io.FileUtil;
import com.aliyun.oss.ClientException;
import com.aliyun.oss.OSSClient;
import com.aliyun.oss.OSSException;
import com.aliyun.oss.model.*;
import com.k123.web.config.OssClientConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Oss 对象存储操作
 * manager可以被service等地方公用的能力类
 * @author <a href="https://github.com/liyupi">程序员鱼皮</a>
 * @from <a href="https://yupi.icu">编程导航知识星球</a>
 */
@Component
@Slf4j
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
    public PutObjectResult putObject(String key, String localFilePath) throws OSSException, ClientException, IOException {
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
    public OSSObject getObject(String key) throws OSSException, ClientException {
        return ossClient.getObject(ossClientConfig.getBucketName(), key);
    }

    /**
     * 从OSS下载文件到本地
     * @param key
     * @param localFilePath
     * @return
     * @throws InterruptedException
     */
    public void download(String key, String localFilePath) throws OSSException, ClientException {
        if (!FileUtil.exist(localFilePath)){
            FileUtil.mkParentDirs(localFilePath);
        }
        ossClient.getObject(new GetObjectRequest(ossClientConfig.getBucketName(), key), new File(localFilePath));
    }

    /**
     * 删除OSS对象
     * @param key
     */
    public void deleteObject(String key) throws OSSException, ClientException {
        ossClient.deleteObject(ossClientConfig.getBucketName(), key);
    }

    /**
     * 批量删除对象
     * @param keys 要删除的对象的keys
     * @throws OSSException
     */
    public List<DeleteObjectsResult> deleteObjects(List<String> keys) throws OSSException, ClientException {
        // 删除文件。Key不能以/开头
        // keys: 需要删除的多个文件完整路径。文件完整路径中不能包含Bucket名称。
        if (keys == null || keys.isEmpty()){
            log.warn("批量删除OSS文件，keys为空");
            return Collections.emptyList();
        }
        int total = keys.size();
        int size = total / 1000;
        int start;
        int end;
        ArrayList<DeleteObjectsResult> deleteObjectsResults = new ArrayList<>();
        //size>0则说明至少有一千数据，size=0说明小于1000
        for (int i = size; i >= 0; i--) {
            //List<T> newList = oldList.subList(0, Math.min(oldList.size(), 1000));(左闭右开）
            //取出当前这1000区间里的keys
            //total = 2010 / size = 2, i = 2 (0, 1000), i = 1 (1000, 2000),       i = 0 (2000, 2010)
            start = (size - i) * 1000;
            end = i == 0 ? total : start + 1000;
            if (start == end) {
                break;
            }
            List<String> curKeys = keys.subList(start, end);
            deleteObjectsResults.add(ossClient.deleteObjects(new DeleteObjectsRequest(ossClientConfig.getBucketName()).withKeys(curKeys).withEncodingType("url")));
        }
        return deleteObjectsResults;
    }


    /**
     * 删除目录（目录实际上就是个前缀）
     * 利用前缀每批获取最多1000个文件，调上面的批量删除进行删除
     * @param prefix
     */
    public void deleteDir(String prefix) throws OSSException, ClientException {
        if (prefix == null || prefix.isBlank()) {
            log.warn("删除目录：prefix为空，禁止清空整个桶");
            return;
        }
        if (prefix.startsWith("/")) {
            log.warn("不允许以/为开头!");
            return;
        }
        // 安全加固：强制末尾带 /，防止前缀误匹配
        if (!prefix.endsWith("/")) {
            prefix = prefix + "/";
        }
        String nextMarker = null;
        ObjectListing objectListing;
        do {
            ListObjectsRequest listObjectsRequest = new ListObjectsRequest(ossClientConfig.getBucketName())
                    .withPrefix(prefix)
                    .withMarker(nextMarker);
            objectListing = ossClient.listObjects(listObjectsRequest);
            List<OSSObjectSummary> summaries = objectListing.getObjectSummaries();
            if (!summaries.isEmpty()) {
                List<String> keys = new ArrayList<>();
                for (OSSObjectSummary s : summaries) {
                    log.info("待删除key：{}", s.getKey());
                    keys.add(s.getKey());
                }
                // 复用你之前写好的批量删除，自带分片、去开头斜杠、日志
                deleteObjects(keys);
            }
            nextMarker = objectListing.getNextMarker();
        } while (objectListing.isTruncated());
    }


}
