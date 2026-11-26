package com.k123.web.manager;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import javax.annotation.Resource;
import java.util.Arrays;

@SpringBootTest
class OssManagerTest {

    @Resource
    private OssManager ossManager;

    @Test
    void deleteObject() {
//        ossManager.deleteObject("generator_picture/2114336671283617793/40XGKatF-dedc2fbd-c0b5-4ca7-a5c6-78a34cd8b1a1.png");
    }

    @Test
    void deleteObjects() {
        ossManager.deleteObjects(Arrays.asList("", ""));
    }

    @Test
    void deleteDir() {
//        ossManager.deleteDir("generator_dist/");
    }
}