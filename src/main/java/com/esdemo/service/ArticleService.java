package com.esdemo.service;

import com.esdemo.common.bean.PageResult;
import com.esdemo.entity.Article;

public interface ArticleService {
    /**
     * 保存文档
     * @param article
     * @return
     */
    boolean save(Article article);

    /**
     * 判断指定id的文档是否存在
     * @param id
     * @return
     */
    boolean exists(String id);

    /**
     * 根据ID删除文档
     * @param id
     * @return
     */
    boolean delete(String id);

    /**
     * 在 author、title、content 三个字段上执行关键词搜索，分页返回。
     * 对每个字段执行 PrefixQuery、TermQuery、MultiMatchQuery 三种查询。
     * 权重：字段间 title(5.0) > author(3.0) > content(1.0)；
     *      同字段内 PrefixQuery > TermQuery > MultiMatchQuery。
     *
     * @param keyword 搜索关键词
     * @param page    页码（从 1 开始）
     * @param size    每页条数
     * @return 分页结果
     */
    PageResult<Article> search(String keyword, int page, int size);
}
