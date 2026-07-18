package com.esdemo.service.impl;

import com.esdemo.common.utils.GsonUtils;
import com.esdemo.common.utils.StringUtils;
import com.esdemo.service.ESIndexCreateService;
import org.elasticsearch.action.admin.indices.alias.Alias;
import org.elasticsearch.client.IndicesClient;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.client.indices.CreateIndexRequest;
import org.elasticsearch.client.indices.CreateIndexResponse;
import org.elasticsearch.client.indices.GetIndexRequest;
import org.elasticsearch.common.unit.TimeValue;
import org.elasticsearch.common.xcontent.XContentType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.HashMap;
import java.util.Map;

@Service
public class ESIndexCreateServiceImpl implements ESIndexCreateService {
    public static final Logger log = LoggerFactory.getLogger(ESIndexCreateServiceImpl.class);

    @Autowired
    private RestHighLevelClient elasticsearchClient;

    private static final String SETTINGS_TEMPLATE = "{\n" +
            "      \"number_of_shards\": 1,\n" +
            "      \"number_of_replicas\": 0,\n" +
            "      \"max_ngram_diff\": 20,\n" +
            "      \"codec\": \"best_compression\",\n" +
            "      \"analysis\": {\n" +
			"            \"char_filter\" : {\n" +
			"                \"tsconvert\" : {\n" +
			"                    \"type\" : \"stconvert\",\n" +
			"                    \"convert_type\" : \"t2s\"\n" +
			"                }\n" +
			"            },\n" +


            "            \"tokenizer\": {\n" +
            "                  \"hanlp_tokenizer\": {\n" +
            "                        \"type\": \"hanlp_nlp_with_stopwords_tokenizer\",\n" +
            "                        \"enableIndexMode\": \"true\",\n" +
            "                        \"enableCustomDictionary\": \"true\",\n" +
            "                        \"enableStopWord\": \"true\",\n" +
            "                        \"enableNumberQuantifierRecognize\": \"true\",\n" +
            "                        \"enableNameRecognize\": \"true\",\n" +
            "                        \"enableTranslatedNameRecognize\": \"true\",\n" +
            "                        \"enableJapaneseNameRecognize\": \"true\",\n" +
            "                        \"enableOrganizationRecognize\": \"true\",\n" +
            "                        \"enablePlaceRecognize\": \"true\",\n" +
            "                        \"enableTraditionalChineseMode\": \"false\"\n" +
            "                  }\n" +
            "            },\n" +

            "            \"analyzer\": {\n" +
            "                  \"#ik_analyzer_name#\": {\n" +
            "                        \"char_filter\": [\n" +
            "                            \"tsconvert\"\n" +
            "                        ],\n" +
            "                        \"tokenizer\": \"ik_max_word\",\n" +
            "                        \"filter\": [\n" +
            "                              \"lowercase\"\n" +
            "                        ]\n" +
            "                  },\n" +
            "                  \"hanlp_analyzer\": {\n" +
            "                        \"char_filter\": [\n" +
            "                            \"tsconvert\"\n" +
            "                        ],\n" +
            "                        \"tokenizer\": \"hanlp_tokenizer\",\n" +
            "                        \"filter\": [\n" +
            "                              \"lowercase\"\n" +
            "                        ]\n" +
            "                  }\n" +

            "            }\n" +

            "      }\n" +
            "}";


    /**
     * 创建Elasticsearch索引
     *
     * @param indexName     索引名称
     * @param indexAlias    索引别名(可以留空)
     * @param ikAnalyzerName    IK分词器名称
     * @param fieldMappings 字段映射
     * @return
     */
    @Override
    public boolean createIndex(String indexName, String indexAlias, String ikAnalyzerName, Map<String, Map<String, Object>> fieldMappings) {
        CreateIndexRequest indexRequest = new CreateIndexRequest(indexName);
        String settings = SETTINGS_TEMPLATE.replace("#ik_analyzer_name#", ikAnalyzerName);
        indexRequest = indexRequest.settings(settings, XContentType.JSON);

        Map<String, Object> mappingsMap = new HashMap<>();
        //禁用_source,如果需要查询后返回某field的原始值，需要显式的为该field设置store=true
        Map<String, Object> sourceMap = new HashMap<>();
        sourceMap.put("enabled", true);
        mappingsMap.put("_source", sourceMap);

        /**
         * "字段名": {
         *       "type": "text",
         *       "index": true,
         *       "store": true,
         *       "analyzer": "like_analyzer"
         *     },
         */
        //每个字段的详细配置请查看 【ES Field mappings配置项详解.txt】文档
        mappingsMap.put("properties", fieldMappings);

        String fieldMappingStr = GsonUtils.toJsonPretty(mappingsMap);
        indexRequest = indexRequest.mapping(fieldMappingStr, XContentType.JSON);
        if (StringUtils.isNotEmpty(indexAlias)) {
            indexRequest = indexRequest.alias(new Alias(indexAlias));
        }
        //创建索引超时时间,默认5s
        indexRequest.setTimeout(TimeValue.timeValueSeconds(5));
        IndicesClient indicesClient = elasticsearchClient.indices();
        try {
            CreateIndexResponse indexResponse = indicesClient.create(indexRequest, RequestOptions.DEFAULT);
            return indexResponse.isAcknowledged();
        } catch (Exception e) {
            log.error("Create Elasticsearch index:[{}] occur exception", indexName);
            return false;
        }
    }

    /**
     * 判断指定索引是否存在
     *
     * @param indexName
     * @return
     */
    @Override
    public boolean existsIndex(String indexName) {
        IndicesClient indicesClient = elasticsearchClient.indices();
        GetIndexRequest getIndexRequest = new GetIndexRequest(indexName);
        try {
            return indicesClient.exists(getIndexRequest, RequestOptions.DEFAULT);
        } catch (Exception e) {
            log.error("As calling the exists method in IndicesClient class to make sure the target index:[{}] exists, we occur exception.", indexName);
        }
        return true;
    }
}
