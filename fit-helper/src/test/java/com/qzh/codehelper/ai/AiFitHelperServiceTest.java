package com.qzh.codehelper.ai;

import jakarta.annotation.Resource;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class AiFitHelperServiceTest {

    @Resource
    private AiFitHelperService aiFitHelperService;

    @Test
    void test() {
        String chat = aiFitHelperService.chat("你好 我是振海");
        System.out.println(chat);
    }
}