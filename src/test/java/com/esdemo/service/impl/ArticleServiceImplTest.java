package com.esdemo.service.impl;

import com.esdemo.common.bean.PageResult;
import com.esdemo.entity.Article;
import com.esdemo.service.ArticleService;
import org.junit.jupiter.api.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.List;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@SpringBootTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class ArticleServiceImplTest {

    private static final Logger log = LoggerFactory.getLogger(ArticleServiceImplTest.class);

    @Autowired
    private ArticleService articleService;

    private static final String HTML_DIR = "E:/世界杯";

    private static final String[] AUTHORS = {
            "钱琨", "王力心", "张子钦", "刘易阳", "张剑",
            "秦路铭", "郭凯", "陆明敏", "刘望春", "张映夏",
            "段治美", "宾成学", "陈茂先", "王力琼"
    };

    private static final Random RANDOM = new Random();

    // ======================== 测试 save() ========================

    @Test
    @Order(1)
    @DisplayName("测试 save - 从 E:/世界杯 目录读取所有 HTML 文件并保存到 ES")
    void testSave() throws Exception {
        File dir = new File(HTML_DIR);
        Assertions.assertTrue(dir.exists() && dir.isDirectory(),
                "HTML 目录不存在: " + HTML_DIR);

        File[] htmlFiles = dir.listFiles((d, name) -> name.endsWith(".html"));
        Assertions.assertNotNull(htmlFiles, "无法读取目录内容");
        Assertions.assertTrue(htmlFiles.length > 0, "目录中没有 HTML 文件");

        log.info("共发现 {} 个 HTML 文件，开始解析并保存...", htmlFiles.length);

        int successCount = 0;
        int failCount = 0;

        for (File htmlFile : htmlFiles) {
            try {
                String htmlContent = new String(Files.readAllBytes(htmlFile.toPath()), StandardCharsets.UTF_8);

                String title = extractTagContent(htmlContent, "title");
                String rawBody = extractTagContent(htmlContent, "body");
                String content = stripHtmlTags(rawBody).trim();

                // 跳过无有效内容的文件
                if (title.isEmpty() && content.isEmpty()) {
                    log.warn("文件无有效内容，跳过: {}", htmlFile.getName());
                    failCount++;
                    continue;
                }

                Article article = Article.builder()
                        .title(title)
                        .content(content)
                        .author(AUTHORS[RANDOM.nextInt(AUTHORS.length)])
                        .build();

                boolean result = articleService.save(article);
                if (result) {
                    successCount++;
                } else {
                    failCount++;
                    log.warn("保存失败: {}", htmlFile.getName());
                }
            } catch (Exception e) {
                failCount++;
                log.error("处理文件异常: {}", htmlFile.getName(), e);
            }
        }

        log.info("保存完成: 成功={}, 失败={}, 总计={}", successCount, failCount, htmlFiles.length);
        Assertions.assertTrue(successCount > 0, "至少应有一条保存成功");
    }

    // ======================== 测试 exists() ========================

    @Test
    @Order(2)
    @DisplayName("测试 exists - 验证文档存在性判断（存在 / 不存在两种场景）")
    void testExists() {
        // 1. 先保存一条文档，拿到生成的 id
        Article article = Article.builder()
                .title("单元测试-exists-验证文档")
                .content("这是一篇用于测试 exists 方法的文章内容。")
                .author(AUTHORS[RANDOM.nextInt(AUTHORS.length)])
                .build();

        boolean saved = articleService.save(article);
        Assertions.assertTrue(saved, "前置保存失败，无法继续测试 exists");
        String savedId = article.getId();
        Assertions.assertNotNull(savedId, "保存后 id 不应为空");
        log.info("前置保存成功，id={}", savedId);

        // 2. 验证存在的文档 → true
        boolean exists = articleService.exists(savedId);
        Assertions.assertTrue(exists, "已保存的文档应该存在");
        log.info("exists({}) = true ✓", savedId);

        // 3. 验证不存在的文档 → false
        boolean notExists = articleService.exists("non_existent_id_999999");
        Assertions.assertFalse(notExists, "不存在的文档应返回 false");
        log.info("exists(non_existent_id_999999) = false ✓");

        // 4. 验证 null / 空字符串 → false
        Assertions.assertFalse(articleService.exists(null), "null 应返回 false");
        Assertions.assertFalse(articleService.exists(""), "空字符串应返回 false");
        log.info("exists(null) / exists(\"\") = false ✓");
    }

    // ======================== 测试 delete() ========================

    @Test
    @Order(3)
    @DisplayName("测试 delete - 先保存再删除，验证删除前后 exists 的变化")
    void testDelete() {
        // 1. 先保存一条文档
        Article article = Article.builder()
                .title("单元测试-delete-验证删除")
                .content("这是一篇用于测试 delete 方法的文章内容。")
                .author(AUTHORS[RANDOM.nextInt(AUTHORS.length)])
                .build();

        boolean saved = articleService.save(article);
        Assertions.assertTrue(saved, "前置保存失败，无法继续测试 delete");
        String savedId = article.getId();
        log.info("前置保存成功，id={}", savedId);

        // 2. 确认文档存在
        Assertions.assertTrue(articleService.exists(savedId), "删除前文档应该存在");

        // 3. 执行删除
        boolean deleted = articleService.delete(savedId);
        Assertions.assertTrue(deleted, "删除操作应返回 true");
        log.info("delete({}) = true ✓", savedId);

        // 4. 验证删除后不再存在
        Assertions.assertFalse(articleService.exists(savedId), "删除后文档不应该存在");
        log.info("删除后 exists({}) = false ✓", savedId);

        // 5. 验证删除不存在的 id → false
        boolean deleteAgain = articleService.delete(savedId);
        Assertions.assertFalse(deleteAgain, "删除已不存在的文档应返回 false");
        log.info("重复删除 delete({}) = false ✓", savedId);
    }

    // ======================== 测试 search() ========================

    /**
     * 搜索关键词常量
     */
    private static final String SEARCH_KEYWORD = "段治美";

    @Test
    @Order(4)
    @DisplayName("测试 search - 搜索「段治美」第1页，每页10条，验证返回结构与数据")
    void testSearch_段治美_第一页() {
        int page = 1;
        int size = 10;

        log.info("===== 开始搜索: keyword={}, page={}, size={} =====", SEARCH_KEYWORD, page, size);
        PageResult<Article> result = articleService.search(SEARCH_KEYWORD, page, size);

        // 1. 结果对象不为 null
        Assertions.assertNotNull(result, "搜索结果不应为 null");

        // 2. 分页参数正确回填
        Assertions.assertEquals(page, result.getPage(), "当前页码应与请求一致");
        Assertions.assertEquals(size, result.getSize(), "每页条数应与请求一致");

        // 3. records 列表不为 null（可能为空列表，但不能是 null）
        Assertions.assertNotNull(result.getRecords(), "records 列表不应为 null");

        // 4. 返回条数不超过 size
        Assertions.assertTrue(result.getRecords().size() <= size,
                "返回条数不应超过 size: expected<=" + size + ", actual=" + result.getRecords().size());

        // 5. total 与 totalPages 的数学一致性
        int expectedTotalPages = result.getTotal() == 0 ? 0
                : (int) Math.ceil((double) result.getTotal() / size);
        Assertions.assertEquals(expectedTotalPages, result.getTotalPages(),
                "totalPages 应等于 ceil(total/size)");

        log.info("搜索结果: total={}, totalPages={}, 本页返回={}",
                result.getTotal(), result.getTotalPages(), result.getRecords().size());

        // 6. 如果有结果，逐条打印并验证高亮
        if (!result.getRecords().isEmpty()) {
            for (int i = 0; i < result.getRecords().size(); i++) {
                Article article = result.getRecords().get(i);
                log.info("  [{}] score={}, id={}, author={}, title={}", i + 1,
                        String.format("%.2f", article.getScore()),
                        article.getId(),
                        article.getAuthor(), article.getTitle());

                // 验证每条记录的 id 不为空（ES _id 必定有值）
                Assertions.assertNotNull(article.getId(), "文档 id 不应为空");
                Assertions.assertFalse(article.getId().isEmpty(), "文档 id 不应为空字符串");

                // 验证每条记录有 score
                Assertions.assertNotNull(article.getScore(), "文档 score 不应为空");
            }
            log.info("===== 搜索「段治美」第1页验证通过 ✓ =====");

            // 7. 验证 score 降序排列
            for (int i = 1; i < result.getRecords().size(); i++) {
                Float prev = result.getRecords().get(i - 1).getScore();
                Float curr = result.getRecords().get(i).getScore();
                Assertions.assertTrue(prev >= curr,
                        String.format("score 应降序排列: 第%d条(%.2f) >= 第%d条(%.2f)",
                                i, prev, i + 1, curr));
            }
            log.info("===== score 降序排列验证通过 ✓ =====");
        } else {
            log.warn("===== 搜索「段治美」无结果，可能 ES 中尚无包含该关键词的数据 =====");
            // 无结果也是一种合法状态，不直接断言失败
            Assertions.assertEquals(0, result.getTotal(), "无结果时 total 应为 0");
            Assertions.assertEquals(0, result.getTotalPages(), "无结果时 totalPages 应为 0");
        }
    }

    @Test
    @Order(5)
    @DisplayName("测试 search - 分页翻页：遍历所有页码，验证总数一致")
    void testSearch_段治美_分页遍历() {
        // 先查第1页拿到 total
        PageResult<Article> firstPage = articleService.search(SEARCH_KEYWORD, 1, 10);
        long total = firstPage.getTotal();

        if (total == 0) {
            log.warn("ES 中无「段治美」相关数据，跳过分页遍历测试");
            Assumptions.assumeTrue(total > 0, "ES 中无相关数据，跳过此测试");
            return;
        }

        int totalPages = firstPage.getTotalPages();
        log.info("总记录数={}, 总页数={}, 开始逐页遍历...", total, totalPages);

        long accumulated = 0;
        for (int p = 1; p <= totalPages; p++) {
            PageResult<Article> pageResult = articleService.search(SEARCH_KEYWORD, p, 10);

            Assertions.assertEquals(p, pageResult.getPage(), "页码回填应一致");
            Assertions.assertNotNull(pageResult.getRecords(), "records 不应为 null");

            // 非最后一页：应满页 (10条)
            if (p < totalPages) {
                Assertions.assertEquals(10, pageResult.getRecords().size(),
                        "非最后一页应满页: page=" + p);
            } else {
                // 最后一页：条数 = total - (totalPages-1)*10
                int expectedLastPageSize = (int) (total - (long) (totalPages - 1) * 10);
                Assertions.assertEquals(expectedLastPageSize, pageResult.getRecords().size(),
                        "最后一页条数应正确: page=" + p);
            }

            accumulated += pageResult.getRecords().size();
            log.info("  第{}页: 返回{}条", p, pageResult.getRecords().size());
        }

        // 累加所有页的条数应等于 total
        Assertions.assertEquals(total, accumulated,
                "所有页累计条数应等于 total: expected=" + total + ", actual=" + accumulated);
        log.info("===== 分页遍历验证通过: 累计={} = total={} ✓ =====", accumulated, total);
    }

    @Test
    @Order(6)
    @DisplayName("测试 search - 自定义每页条数：size=5 验证分页粒度")
    void testSearch_段治美_自定义PageSize() {
        int customSize = 5;

        PageResult<Article> result = articleService.search(SEARCH_KEYWORD, 1, customSize);

        Assertions.assertNotNull(result);
        Assertions.assertEquals(customSize, result.getSize(), "size 应回填为请求值");

        if (result.getTotal() > 0) {
            Assertions.assertTrue(result.getRecords().size() <= customSize,
                    "返回条数不应超过自定义 size");

            // 验证 totalPages 基于 size=5 计算
            int expectedPages = (int) Math.ceil((double) result.getTotal() / customSize);
            Assertions.assertEquals(expectedPages, result.getTotalPages(),
                    "totalPages 应基于 size=" + customSize + " 计算");
            log.info("size={} 搜索通过: total={}, totalPages={}, 本页={}",
                    customSize, result.getTotal(), result.getTotalPages(), result.getRecords().size());
        } else {
            Assumptions.assumeTrue(result.getTotal() > 0, "无数据，跳过");
        }
    }

    @Test
    @Order(7)
    @DisplayName("测试 search - 边界场景：空关键词、null关键词、page=0")
    void testSearch_边界场景() {
        // 1. 空关键词 → 返回空结果
        PageResult<Article> emptyResult = articleService.search("", 1, 10);
        Assertions.assertNotNull(emptyResult, "空关键词结果不应为 null");
        Assertions.assertTrue(emptyResult.getRecords().isEmpty(), "空关键词应返回空列表");
        Assertions.assertEquals(0, emptyResult.getTotal(), "空关键词 total 应为 0");
        log.info("空关键词搜索 → 返回空结果 ✓");

        // 2. null 关键词 → 返回空结果
        PageResult<Article> nullResult = articleService.search(null, 1, 10);
        Assertions.assertNotNull(nullResult, "null 关键词结果不应为 null");
        Assertions.assertTrue(nullResult.getRecords().isEmpty(), "null 关键词应返回空列表");
        Assertions.assertEquals(0, nullResult.getTotal(), "null 关键词 total 应为 0");
        log.info("null 关键词搜索 → 返回空结果 ✓");

        // 3. page=0 → 应被修正为 page=1（参数保护）
        PageResult<Article> zeroPageResult = articleService.search(SEARCH_KEYWORD, 0, 10);
        Assertions.assertNotNull(zeroPageResult);
        Assertions.assertEquals(1, zeroPageResult.getPage(), "page=0 应被修正为 1");
        log.info("page=0 参数保护 → 修正为 page=1 ✓");

        // 4. page 为负数 → 应被修正为 page=1
        PageResult<Article> negPageResult = articleService.search(SEARCH_KEYWORD, -5, 10);
        Assertions.assertEquals(1, negPageResult.getPage(), "page=-5 应被修正为 1");
        log.info("page=-5 参数保护 → 修正为 page=1 ✓");

        // 5. size 超大 → 应被限制为 200
        PageResult<Article> hugeSizeResult = articleService.search(SEARCH_KEYWORD, 1, 99999);
        Assertions.assertEquals(200, hugeSizeResult.getSize(), "size=99999 应被限制为 200");
        log.info("size=99999 参数保护 → 限制为 200 ✓");

        // 6. size 为负数 → 应被修正为 1
        PageResult<Article> negSizeResult = articleService.search(SEARCH_KEYWORD, 1, -10);
        Assertions.assertEquals(1, negSizeResult.getSize(), "size=-10 应被修正为 1");
        log.info("size=-10 参数保护 → 修正为 1 ✓");
    }

    @Test
    @Order(8)
    @DisplayName("测试 search - 验证高亮标签：搜索结果中匹配字段应包含 <em> 标签")
    void testSearch_段治美_高亮验证() {
        PageResult<Article> result = articleService.search(SEARCH_KEYWORD, 1, 10);

        if (result.getTotal() == 0) {
            Assumptions.assumeTrue(result.getTotal() > 0, "ES 中无相关数据，跳过高亮验证");
            return;
        }

        log.info("共 {} 条结果，检查高亮标签...", result.getRecords().size());

        boolean anyHighlightFound = false;
        for (Article article : result.getRecords()) {
            boolean authorHighlighted = containsEmTag(article.getAuthor());
            boolean titleHighlighted = containsEmTag(article.getTitle());
            boolean contentHighlighted = containsEmTag(article.getContent());

            if (authorHighlighted || titleHighlighted || contentHighlighted) {
                anyHighlightFound = true;
                log.info("  id={} 高亮命中: author={}, title={}, content={}",
                        article.getId(), authorHighlighted, titleHighlighted, contentHighlighted);
            }
        }

        // 至少有一条结果应该包含高亮标签
        Assertions.assertTrue(anyHighlightFound,
                "搜索结果中至少应有一条包含 <em> 高亮标签");
        log.info("===== 高亮标签验证通过 ✓ =====");
    }

    // ======================== search 测试辅助方法 ========================

    /**
     * 判断文本中是否包含关键词（兼容高亮 <em> 标签包裹的情况）
     */
    private boolean containsKeyword(String text, String keyword) {
        if (text == null || keyword == null) {
            return false;
        }
        // 去除 <em> 标签后做纯文本匹配
        String plainText = text.replace("<em>", "").replace("</em>", "");
        return plainText.contains(keyword);
    }

    /**
     * 判断文本中是否包含 <em> 高亮标签
     */
    private boolean containsEmTag(String text) {
        return text != null && text.contains("<em>") && text.contains("</em>");
    }

    // ======================== HTML 解析辅助方法 ========================

    /**
     * 提取 HTML 中指定标签的内容（支持标签带属性的情况）
     *
     * @param html     原始 HTML 字符串
     * @param tagName  标签名，如 "title" / "body"
     * @return 标签内的文本内容（含内嵌 HTML 标签），未匹配则返回空字符串
     */
    private String extractTagContent(String html, String tagName) {
        // 匹配 <title ...>内容</title> 或 <body ...>内容</body>
        String regex = "<" + tagName + "[^>]*>(.*?)</" + tagName + ">";
        Pattern pattern = Pattern.compile(regex, Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
        Matcher matcher = pattern.matcher(html);
        if (matcher.find()) {
            return matcher.group(1);
        }
        return "";
    }

    /**
     * 移除 HTML 标签，保留纯文本内容
     * 同时处理常见的 HTML 实体字符
     *
     * @param html 含 HTML 标签的字符串
     * @return 纯文本
     */
    private String stripHtmlTags(String html) {
        if (html == null || html.isEmpty()) {
            return "";
        }
        // 移除 HTML 注释 <!-- ... -->
        String text = html.replaceAll("<!--.*?-->", "");
        // 移除所有 HTML 标签
        text = text.replaceAll("<[^>]+>", "");
        // 替换常见 HTML 实体
        text = text.replace("&nbsp;", " ")
                   .replace("&amp;", "&")
                   .replace("&lt;", "<")
                   .replace("&gt;", ">")
                   .replace("&quot;", "\"")
                   .replace("&#39;", "'")
                   .replace("&ldquo;", "\u201C")
                   .replace("&rdquo;", "\u201D");
        // 压缩多余空白
        text = text.replaceAll("[\\t\\r\\n]+", "\n")
                   .replaceAll(" {2,}", " ");
        return text;
    }
}
