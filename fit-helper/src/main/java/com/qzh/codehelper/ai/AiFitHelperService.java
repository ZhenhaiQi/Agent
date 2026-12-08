package com.qzh.codehelper.ai;

import dev.langchain4j.service.SystemMessage;
import dev.langchain4j.service.spring.AiService;

/**
 * @author qizhenhai
 */

//@AiService
public interface AiFitHelperService {

    @SystemMessage(fromResource = "system-prompt.txt")
    public String chat(String userMessage);
}
