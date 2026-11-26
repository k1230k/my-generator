package com.k123.web.manager;

import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.stereotype.Component;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class CacheManager {

    //RedisTemplate 默认的序列化器，会把 key、value 序列化成 JDK 二进制序列化
    @Resource
    private RedisTemplate<String, Object> redisTemplate;

    Cache<String, Object> localCache = Caffeine.newBuilder()
            .expireAfterWrite(100, TimeUnit.MINUTES)
            .maximumSize(10_000)
            .build();


// 查找缓存，如果缓存不存在则生成缓存元素,  如果无法生成则返回null
//    graph = localCache.get(key, k -> createExpensiveGraph(key));


    /**
     * 写入本地缓存和redis缓存
     * @param key
     * @param value
     */
    public void put(String key, Object value) {
        // 添加或者更新一个缓存元素
        localCache.put(key, value);

        redisTemplate.opsForValue().set(key, value,100, TimeUnit.MINUTES);
    }

    /**
     * 获取本地缓存
     * @param key
     * @return
     */
    public Object get(String key) {
        // 查找一个缓存元素， 没有查找到的时候返回null
        // 先查本地缓存
//        Object value = localCache.getIfPresent(key);
//        if (value != null) {
//            log.info("走了本地缓存");
//            return value;
//        }
//        不存在则查redis
        Object value = null;
        value = redisTemplate.opsForValue().get(key);
        if (value != null) {
            localCache.put(key, value);
            log.info("走了redis");
            return value;
        }

        value = localCache.getIfPresent(key);
        if (value != null) {
            log.info("走了本地缓存");
            return value;
        }
        return value;
    }


    /**
     * 移除本地缓存和redis缓存
     * @param key
     */
    public void delete(String key) {
        // 移除一个缓存元素
        localCache.invalidate(key);

        redisTemplate.delete(key);
    }

    /**
     * 删除一批缓存
     */
//    public void deleteByPrefix(String key) {
//        if (key == null) {
//            return;
//        }
//        // 1. Redis 扫描删除所有前缀匹配的key
//        redisTemplate.delete(key);
//
//        localCache.invalidateAll();
//    }

    /**
     * 按前缀删除 Redis 缓存 + 清空本地缓存
     *
     * @param prefix Key 前缀，例如 "generator:page:"
     */
    public void deleteByPrefix(String prefix) {
        // 防空校验：prefix 为空时 pattern 会变成 "*"，等于扫全库删除，必须拦截
        if (prefix == null || prefix.trim().isEmpty()) {
            log.warn("deleteByPrefix: prefix 为空，已跳过删除，防止误删全库");
            return;
        }

        String pattern = prefix + "*";
        // SCAN 的 count 只是“提示值”，一次返回量可能多可能少，必须循环到 hasNext() == false
        final int scanCount = 1000;
        // 每积累 500 个 key 批量删除一次，减少 RTT 次数
        final int batchSize = 500;
        List<String> batch = new ArrayList<>(batchSize);
        long totalDeleted = 0L;

        // Cursor 实现了 Closeable，用 try-with-resources 保证游标释放
        try (Cursor<String> cursor = redisTemplate.scan(
                ScanOptions.scanOptions()
                        .match(pattern)
                        .count(scanCount)
                        .build())) {

            while (cursor.hasNext()) {
                batch.add(cursor.next());
                if (batch.size() >= batchSize) {
                    totalDeleted += batchDelete(batch);
                    batch.clear();
                }
            }
        } catch (Exception e) {
            log.error("按前缀扫描 redis 失败，prefix={}", prefix, e);
        }

        // 清理最后一批
        if (!batch.isEmpty()) {
            totalDeleted += batchDelete(batch);
        }

        log.info("deleteByPrefix 删除完成，prefix={}，共删除 {} 个 redis key", prefix, totalDeleted);

        // 最后清空本地缓存（保守做法）
        // 如果想更精准，可换成：localCache.asMap().keySet().removeIf(k -> k.startsWith(prefix));
        localCache.invalidateAll();
    }

    /**
     * 批量删除，优先 UNLINK（异步删除，对主线程更友好），异常时降级 DEL
     */
    private long batchDelete(List<String> keys) {
        try {
            Long n = redisTemplate.unlink(keys);
            return n == null ? 0L : n;
        } catch (Exception e) {
            log.warn("UNLINK 批量删除失败，降级为 DEL，keys.size={}", keys.size(), e);
            Long n = redisTemplate.delete(keys);
            return n == null ? 0L : n;
        }
    }



}
