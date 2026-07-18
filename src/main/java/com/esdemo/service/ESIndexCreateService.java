package com.esdemo.service;

import java.util.Map;

public interface ESIndexCreateService {
    /**
     * 创建Elasticsearch索引
     *
     * @param indexName     索引名称
     * @param indexAlias    索引别名(可以留空)
     * @param ikAnalyzerName    IK分词器名称
     * @param fieldMappings 字段映射
     * @return
     */
    boolean createIndex(String indexName, String indexAlias, String ikAnalyzerName, Map<String, Map<String, Object>> fieldMappings);

    /**
     * 判断索引是否存在
     *
     * @param indexName
     * @return
     */
    boolean existsIndex(String indexName);
}
