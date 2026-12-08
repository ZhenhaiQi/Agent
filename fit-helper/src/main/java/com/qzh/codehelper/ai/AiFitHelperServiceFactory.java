package com.qzh.codehelper.ai;

import dev.langchain4j.model.chat.ChatModel;
import dev.langchain4j.service.AiServices;
import jakarta.annotation.Resource;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * @author qizhenhai
 */
@Configuration
public class AiFitHelperServiceFactory {
    @Resource
    private ChatModel openAiChatModel;

    @Bean
    public AiFitHelperService aiFitHelperService() {
        return AiServices.create(AiFitHelperService.class, openAiChatModel);
    }
}
