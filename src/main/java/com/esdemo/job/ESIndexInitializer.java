package com.esdemo.job;

import com.esdemo.common.utils.GsonUtils;
import com.esdemo.common.utils.ResourceFileUtils;
import com.esdemo.service.ESIndexCreateService;
import com.google.gson.reflect.TypeToken;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

import javax.annotation.PostConstruct;
import java.util.Map;

/**
 * 初始化ES Index
 */
@Component
public class ESIndexInitializer {
    public static final Logger log = LoggerFactory.getLogger(ESIndexInitializer.class);

    @Autowired
    private ESIndexCreateService esIndexCreateService;

    private static final String[] indexArray = {
            "article"
    };

    private static final String ikAnalyzerName = "ik_analyzer";

    @PostConstruct
    public void init() {
        for (String indexName : indexArray) {
            if (esIndexCreateService.existsIndex(indexName)) {
                log.warn("The current index:[{}] already exists, so skip and do not process it.", indexName);
                continue;
            }
            String jsonFilePath = "es/" + indexName + ".json";
            String indexFieldSettings = ResourceFileUtils.readResourceFile(jsonFilePath);
            if (null == indexFieldSettings || "".equals(indexFieldSettings)) {
                log.warn("the index field settings in the specified json file:[{}] was empty or that file doesn't exists.", jsonFilePath);
                continue;
            }
            Map<String, Map<String, Object>> indexMappings = GsonUtils.fromJson(indexFieldSettings, new TypeToken<Map<String, Map<String, Object>>>(){}.getType());
            if (null == indexMappings) {
                log.warn("the index field settings in the specified json file:[{}] was invalid,please check it out and try it again.", jsonFilePath);
                continue;
            }
            /*threadPoolExecutor.submit(() -> {
                log.info("Begin to initialize the ES Index:{}", indexName);
                boolean createResult = esIndexCreateService.createIndex(indexName, null, ikAnalyzerName, indexMappings);
                log.info("the index:[{}] was created {}", indexName, createResult ? "successfully" : "failed");
            });*/
            log.info("Begin to initialize the ES Index:{}", indexName);
            boolean createResult = esIndexCreateService.createIndex(indexName, null, ikAnalyzerName, indexMappings);
            log.info("the index:[{}] was created {}", indexName, createResult ? "successfully" : "failed");
        }
    }
}
