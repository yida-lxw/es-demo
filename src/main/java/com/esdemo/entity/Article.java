package com.esdemo.entity;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.annotation.Transient;
import org.springframework.data.elasticsearch.annotations.Document;
import org.springframework.data.elasticsearch.annotations.Field;
import org.springframework.data.elasticsearch.annotations.FieldType;
import org.springframework.data.elasticsearch.annotations.InnerField;
import org.springframework.data.elasticsearch.annotations.MultiField;

/**
 * 用户实体 — 演示 ES 文档映射
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(indexName = "article")
public class Article {

    @Field(type = FieldType.Keyword, store = true)
    private String id;

    @MultiField(
            mainField = @Field(
                    type = FieldType.Text,
                    store = true,
                    norms = false,
                    analyzer = "hanlp_analyzer"
            ),
            otherFields = {
                    @InnerField(
                            suffix = "keyword",
                            type = FieldType.Keyword
                    )
            }
    )
    private String author;

    @MultiField(
            mainField = @Field(
                    type = FieldType.Text,
                    store = true,
                    norms = false,
                    analyzer = "hanlp_analyzer"
            ),
            otherFields = {
                    @InnerField(
                            suffix = "keyword",
                            type = FieldType.Keyword
                    )
            }
    )
    private String title;

    @MultiField(
            mainField = @Field(
                    type = FieldType.Text,
                    store = true,
                    norms = false,
                    analyzer = "hanlp_analyzer"
            ),
            otherFields = {
                    @InnerField(
                            suffix = "keyword",
                            type = FieldType.Keyword
                    )
            }
    )
    private String content;

    /**
     * ES 查询返回的相关性评分，仅内存使用，不持久化到索引
     */
    @Transient
    private Float score;




}
