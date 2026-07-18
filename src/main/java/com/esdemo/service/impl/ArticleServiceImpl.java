package com.esdemo.service.impl;

import com.esdemo.common.bean.PageResult;
import com.esdemo.common.utils.GsonUtils;
import com.esdemo.common.utils.IdGenerator;
import com.esdemo.common.utils.StringUtils;
import com.esdemo.entity.Article;
import com.esdemo.service.ArticleService;
import org.elasticsearch.action.DocWriteResponse;
import org.elasticsearch.action.delete.DeleteRequest;
import org.elasticsearch.action.delete.DeleteResponse;
import org.elasticsearch.action.get.GetRequest;
import org.elasticsearch.action.index.IndexRequest;
import org.elasticsearch.action.index.IndexResponse;
import org.elasticsearch.action.search.SearchRequest;
import org.elasticsearch.action.search.SearchResponse;
import org.elasticsearch.action.support.WriteRequest;
import org.elasticsearch.action.update.UpdateRequest;
import org.elasticsearch.action.update.UpdateResponse;
import org.elasticsearch.client.RequestOptions;
import org.elasticsearch.client.RestHighLevelClient;
import org.elasticsearch.common.unit.TimeValue;
import org.elasticsearch.common.xcontent.XContentType;
import org.elasticsearch.index.query.BoolQueryBuilder;
import org.elasticsearch.index.query.MultiMatchQueryBuilder;
import org.elasticsearch.index.query.QueryBuilders;
import org.elasticsearch.search.SearchHit;
import org.elasticsearch.search.builder.SearchSourceBuilder;
import org.elasticsearch.search.sort.SortOrder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightBuilder;
import org.elasticsearch.search.fetch.subphase.highlight.HighlightField;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;

@Service
public class ArticleServiceImpl implements ArticleService {

    private static final Logger log = LoggerFactory.getLogger(ArticleServiceImpl.class);

    /**
     * Article 文档所在索引名，与实体 @Document(indexName = "article") 一致
     */
    private static final String INDEX_NAME = "article";

    @Autowired
    private RestHighLevelClient elasticsearchClient;

    /**
     * 保存文档
     * <p>
     * 如果 id 为空：
     *   由 IdGenerator 生成唯一 id，直接执行插入。
     * 如果 id 不为空：
     *   先判断该 id 的文档是否已存在。存在 → 执行更新；不存在 → 以该 id 执行插入。
     *
     * @param article 待保存的文章
     * @return true 表示保存成功
     */
    @Override
    public boolean save(Article article) {
        try {
            if (StringUtils.isEmpty(article.getId())) {
                // id 为空 → 生成 id 并插入
                article.setId(IdGenerator.getInstance().nextIdStr());
                return doInsert(article);
            } else {
                // id 不为空 → 根据是否存在决定更新或插入
                if (exists(article.getId())) {
                    return doUpdate(article);
                } else {
                    return doInsert(article);
                }
            }
        } catch (Exception e) {
            log.error("保存 Article 文档失败, id={}, title={}", article.getId(), article.getTitle(), e);
            return false;
        }
    }

    /**
     * 判断指定 id 的文档是否在索引中存在
     *
     * @param id 文档 id
     * @return true 表示存在
     */
    @Override
    public boolean exists(String id) {
        if (StringUtils.isEmpty(id)) {
            return false;
        }
        try {
            GetRequest getRequest = new GetRequest(INDEX_NAME, id);
            return elasticsearchClient.exists(getRequest, RequestOptions.DEFAULT);
        } catch (Exception e) {
            log.error("判断 Article 文档是否存在时发生异常, id={}", id, e);
            return false;
        }
    }

    /**
     * 根据 id 删除文档
     *
     * @param id 文档 id
     * @return true 表示删除成功（或文档本就不存在）
     */
    @Override
    public boolean delete(String id) {
        if (StringUtils.isEmpty(id)) {
            log.warn("删除 Article 文档时 id 为空");
            return false;
        }
        try {
            DeleteRequest deleteRequest = new DeleteRequest(INDEX_NAME, id);
            deleteRequest.setRefreshPolicy(WriteRequest.RefreshPolicy.IMMEDIATE);
            DeleteResponse deleteResponse = elasticsearchClient.delete(deleteRequest, RequestOptions.DEFAULT);
            boolean deleted = deleteResponse.getResult() == DocWriteResponse.Result.DELETED;
            if (deleted) {
                log.info("删除 Article 文档成功, id={}", id);
            } else {
                log.warn("删除 Article 文档失败, 返回结果: {}, id={}", deleteResponse.getResult(), id);
            }
            return deleted;
        } catch (Exception e) {
            log.error("删除 Article 文档时发生异常, id={}", id, e);
            return false;
        }
    }

    /**
     * 在 author、title、content 三个字段上执行关键词搜索，分页返回。
     * <p>
     * 对每个字段同时执行三种查询：PrefixQuery、TermQuery、MultiMatchQuery。
     * 权重体系：
     *   字段间：title(5.0) > author(3.0) > content(1.0)
     *   同字段内查询类型：PrefixQuery(1.0) > TermQuery(0.6) > MultiMatchQuery(0.3)
     *
     * @param keyword 搜索关键词
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @return 分页结果，无匹配时返回空记录
     */
    @Override
    public PageResult<Article> search(String keyword, int page, int size) {
        if (StringUtils.isEmpty(keyword)) {
            log.warn("搜索关键词为空");
            return PageResult.empty(page, size);
        }

        // 参数保护
        int safePage = Math.max(page, 1);
        int safeSize = Math.min(Math.max(size, 1), 200);

        try {
            // 1. 构建复合查询：对每个字段执行 PrefixQuery + TermQuery + MultiMatchQuery
            //    ================================================================================
            //    两层权重体系：
            //      字段间权重：title(5.0) > author(3.0) > content(1.0)
            //      同字段内查询类型权重：Prefix(1.0) > Term(0.6) > MultiMatch(0.3)
            //    boost = 字段权重 × 查询类型权重
            //    ================================================================================
            //    最终 boost 矩阵：
            //      | 字段   | Prefix | Term | MultiMatch |
            //      | title  |  5.0   | 3.0  |    1.5     |
            //      | author |  3.0   | 1.8  |    0.9     |
            //      | content|  1.0   | 0.6  |    0.3     |
            //    ================================================================================

            final float TITLE_BOOST   = 800.0f;
            final float AUTHOR_BOOST  = 200.0f;
            final float CONTENT_BOOST = 50.0f;

            final float PREFIX_BOOST     = 20.0f;  // 同字段内权重最高
            final float TERM_BOOST       = 10f;  // 同字段内权重中等
            final float MULTIMATCH_BOOST = 0.5f;  // 同字段内权重最低

            BoolQueryBuilder boolQuery = QueryBuilders.boolQuery();

            // --- PrefixQuery（同字段内权重最高）---
            boolQuery.should(QueryBuilders.prefixQuery("title", keyword).boost(TITLE_BOOST * PREFIX_BOOST));
            boolQuery.should(QueryBuilders.prefixQuery("author", keyword).boost(AUTHOR_BOOST * PREFIX_BOOST));
            boolQuery.should(QueryBuilders.prefixQuery("content", keyword).boost(CONTENT_BOOST * PREFIX_BOOST));

            // --- TermQuery（同字段内权重中等）---
            boolQuery.should(QueryBuilders.termQuery("title", keyword).boost(TITLE_BOOST * TERM_BOOST));
            boolQuery.should(QueryBuilders.termQuery("author", keyword).boost(AUTHOR_BOOST * TERM_BOOST));
            boolQuery.should(QueryBuilders.termQuery("content", keyword).boost(CONTENT_BOOST * TERM_BOOST));

            // --- MultiMatchQuery（同字段内权重最低，跨字段搜索）---
            MultiMatchQueryBuilder multiMatchQuery = QueryBuilders.multiMatchQuery(keyword)
                    .type(MultiMatchQueryBuilder.Type.MOST_FIELDS)
                    .tieBreaker(0.3f)
                    .field("title", TITLE_BOOST * MULTIMATCH_BOOST)
                    .field("author", AUTHOR_BOOST * MULTIMATCH_BOOST)
                    .field("content", CONTENT_BOOST * MULTIMATCH_BOOST);
            boolQuery.should(multiMatchQuery);

            // 至少匹配一个 should 子句（纯 should 默认即 min=1，显式声明更清晰）
            boolQuery.minimumShouldMatch(1);

            // 2. 构建分页 + 高亮 + 按相关性评分降序排序
            SearchSourceBuilder sourceBuilder = new SearchSourceBuilder()
                    .query(boolQuery)
                    .sort("_score", SortOrder.DESC)   // 显式按 ES 评分降序排列
                    .trackTotalHits(true)              // 精确统计总命中数，保证评分排序正确
                    .from((safePage - 1) * safeSize)
                    .size(safeSize)
                    .timeout(new TimeValue(10, TimeUnit.SECONDS))
                    // 高亮：让调用方知道匹配了哪个字段
                    .highlighter(new HighlightBuilder()
                            .field("author")
                            .field("title")
                            .field("content")
                            .fragmentSize(100)
                            .numOfFragments(1)
                            .noMatchSize(0)
                            .preTags("<em>")
                            .postTags("</em>"));

            // 3. 执行搜索
            SearchRequest searchRequest = new SearchRequest(INDEX_NAME).source(sourceBuilder);
            SearchResponse searchResponse = elasticsearchClient.search(searchRequest, RequestOptions.DEFAULT);

            // 4. 解析结果
            long total = searchResponse.getHits().getTotalHits().value;
            if (total == 0) {
                return PageResult.empty(safePage, safeSize);
            }

            List<Article> articles = new ArrayList<>();
            for (SearchHit hit : searchResponse.getHits().getHits()) {
                Article article = hitToArticle(hit);
                articles.add(article);
                log.debug("命中文档 id={}, score={}, author={}, title={}",
                        hit.getId(), hit.getScore(), article.getAuthor(), article.getTitle());
            }

            log.info("搜索完成, keyword={}, page={}, size={}, total={}",
                    keyword, safePage, safeSize, total);
            return PageResult.of(articles, total, safePage, safeSize);

        } catch (Exception e) {
            log.error("ES 搜索失败, keyword={}, page={}, size={}", keyword, page, size, e);
            return PageResult.empty(page, size);
        }
    }

    // ======================== 内部辅助方法 ========================

    /**
     * 将 SearchHit 转为 Article 实体
     */
    private Article hitToArticle(SearchHit hit) {
        Map<String, Object> sourceMap = hit.getSourceAsMap();
        Article article = GsonUtils.fromJson(GsonUtils.toJson(sourceMap), Article.class);
        article.setId(hit.getId());
        article.setScore(hit.getScore());   // 注入 ES 评分

        // 注入高亮片段（如果有匹配的高亮字段，优先使用高亮值）
        Map<String, HighlightField> highlightFields = hit.getHighlightFields();
        if (highlightFields != null && !highlightFields.isEmpty()) {
            if (highlightFields.containsKey("author")) {
                article.setAuthor(highlightFields.get("author").getFragments()[0].string());
            }
            if (highlightFields.containsKey("title")) {
                article.setTitle(highlightFields.get("title").getFragments()[0].string());
            }
            if (highlightFields.containsKey("content")) {
                article.setContent(highlightFields.get("content").getFragments()[0].string());
            }
        }
        return article;
    }

    /**
     * 执行插入操作
     */
    private boolean doInsert(Article article) {
        try {
            IndexRequest indexRequest = new IndexRequest(INDEX_NAME)
                    .id(article.getId())
                    .source(toSourceMap(article), XContentType.JSON)
                    .setRefreshPolicy(WriteRequest.RefreshPolicy.IMMEDIATE);
            IndexResponse indexResponse = elasticsearchClient.index(indexRequest, RequestOptions.DEFAULT);
            boolean success = indexResponse.getResult() == DocWriteResponse.Result.CREATED
                    || indexResponse.getResult() == DocWriteResponse.Result.UPDATED;
            if (success) {
                log.info("插入 Article 文档成功, id={}, title={}", article.getId(), article.getTitle());
            }
            return success;
        } catch (Exception e) {
            log.error("插入 Article 文档异常, id={}", article.getId(), e);
            throw new RuntimeException(e);
        }
    }

    /**
     * 执行更新操作
     */
    private boolean doUpdate(Article article) {
        try {
            UpdateRequest updateRequest = new UpdateRequest(INDEX_NAME, article.getId())
                    .doc(toSourceMap(article), XContentType.JSON)
                    .setRefreshPolicy(WriteRequest.RefreshPolicy.IMMEDIATE);
            UpdateResponse updateResponse = elasticsearchClient.update(updateRequest, RequestOptions.DEFAULT);
            boolean success = updateResponse.getResult() == DocWriteResponse.Result.UPDATED
                    || updateResponse.getResult() == DocWriteResponse.Result.NOOP;
            if (success) {
                log.info("更新 Article 文档成功, id={}, title={}", article.getId(), article.getTitle());
            }
            return success;
        } catch (Exception e) {
            log.error("更新 Article 文档异常, id={}", article.getId(), e);
            throw new RuntimeException(e);
        }
    }

    /**
     * 将 Article 对象转为 ES 需要的 Map 结构
     */
    private Map<String, Object> toSourceMap(Article article) {
        String json = GsonUtils.toJson(article);
        Map<String, Object> map = GsonUtils.toMap(json);
        // 移除 id 字段，ES 使用 _id 元数据，不需要在 _source 中重复存储
        map.remove("id");
        return map;
    }
}
