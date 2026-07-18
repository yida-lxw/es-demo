package com.esdemo.common.utils;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.CloseableHttpResponse;
import org.apache.http.client.methods.HttpGet;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.entity.StringEntity;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Map;

/**
 * HTTP客户端工具类（使用连接池）
 */
public class HttpClientUtils {

    private static final Logger logger = LoggerFactory.getLogger(HttpClientUtils.class);
    private static final ObjectMapper objectMapper = new ObjectMapper();
    private static final PoolingHttpClientConnectionManager connectionManager;
    private static final RequestConfig defaultRequestConfig;

    static {
        // 创建连接池管理器
        connectionManager = new PoolingHttpClientConnectionManager();

        // 设置最大连接数
        connectionManager.setMaxTotal(200);

        // 设置每个路由的最大连接数
        connectionManager.setDefaultMaxPerRoute(50);

        // 创建默认请求配置
        defaultRequestConfig = RequestConfig.custom()
                .setConnectTimeout(5000)  // 连接超时时间（毫秒）
                .setSocketTimeout(30000)  //  socket超时时间（毫秒）
                .setConnectionRequestTimeout(2000)  // 从连接池获取连接的超时时间（毫秒）
                .build();

        logger.info("HttpClient连接池初始化完成 - 最大连接数: {}, 每个路由最大连接数: {}",
                connectionManager.getMaxTotal(), connectionManager.getDefaultMaxPerRoute());
    }

    /**
     * 获取HttpClient实例
     *
     * @return CloseableHttpClient实例
     */
    private static CloseableHttpClient getHttpClient() {
        return org.apache.http.impl.client.HttpClients.custom()
                .setConnectionManager(connectionManager)
                .setDefaultRequestConfig(defaultRequestConfig)
                .build();
    }

    /**
     * 下载文件到本地指定目录
     *
     * @param url           请求URL
     * @param token         用户token
     * @param params        请求参数（JSON格式）
     * @param saveDirectory 本地保存目录
     * @return 保存的文件完整路径
     * @throws Exception 下载异常
     */
    public static String downloadFile(String url, String token, Map<String, Object> params, String saveDirectory) throws Exception {
        logger.info("开始下载文件，URL: {}, 保存目录: {}", url, saveDirectory);

        CloseableHttpClient httpClient = null;
        CloseableHttpResponse response = null;

        try {
            // 构建请求体
            String jsonBody = params != null ? objectMapper.writeValueAsString(params) : "{}";

            // 创建POST请求
            HttpPost httpPost = new HttpPost(url);
            httpPost.setHeader("Content-Type", "application/json");
            httpPost.setHeader("token", token);
            httpPost.setEntity(new StringEntity(jsonBody, StandardCharsets.UTF_8));

            // 获取HttpClient实例
            httpClient = getHttpClient();

            // 执行请求
            response = httpClient.execute(httpPost);

            // 检查响应状态码
            int statusCode = response.getStatusLine().getStatusCode();
            if (statusCode != 200) {
                throw new RuntimeException("下载失败，HTTP状态码：" + statusCode);
            }

            // 从响应头获取文件名
            String contentDisposition = response.getFirstHeader("Content-Disposition") != null
                    ? response.getFirstHeader("Content-Disposition").getValue() : "";
            String fileName = extractFileName(contentDisposition);

            if (fileName == null || fileName.isEmpty()) {
                fileName = "downloaded_file_" + System.currentTimeMillis();
                logger.warn("未能从响应头获取文件名，使用默认文件名: {}", fileName);
            }

            // 创建保存目录
            Path directory = Paths.get(saveDirectory);
            if (!directory.toFile().exists()) {
                boolean created = directory.toFile().mkdirs();
                if (created) {
                    logger.info("创建目录成功: {}", saveDirectory);
                }
            }

            // 保存文件
            Path filePath = directory.resolve(fileName);
            long fileSize = saveToFile(response.getEntity().getContent(), filePath);

            logger.info("文件下载成功: {}, 大小: {} bytes", filePath.toAbsolutePath(), fileSize);
            return filePath.toString();

        } catch (Exception e) {
            logger.error("下载文件失败: {}", e.getMessage(), e);
            throw e;
        } finally {
            // 确保资源被正确关闭
            if (response != null) {
                try {
                    response.close();
                } catch (IOException e) {
                    logger.error("关闭响应失败", e);
                }
            }
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭HttpClient失败", e);
                }
            }
        }
    }

    /**
     * 下载文件到本地指定目录（简化版，直接传递参数对象）
     *
     * @param baseUrl       基础URL（如：http://localhost:8080）
     * @param apiPath       API路径（如：/filetransfer/downloadfile）
     * @param token         用户token
     * @param userFilePath  用户文件路径
     * @param isDir         是否为目录，0=文件，1=目录
     * @param saveDirectory 本地保存目录
     * @return 保存的文件完整路径
     * @throws Exception 下载异常
     */
    public static String downloadFile(String baseUrl, String apiPath, String token,
                                      String userFilePath, Integer isDir, String saveDirectory) throws Exception {
        String url = baseUrl + apiPath;

        Map<String, Object> params = new java.util.HashMap<>();
        params.put("userFilePath", userFilePath);
        params.put("isDir", isDir != null ? isDir : 0);

        return downloadFile(url, token, params, saveDirectory);
    }

    /**
     * 发送GET请求
     *
     * @param url   请求URL
     * @param token 用户token（可为null）
     * @return 响应字符串
     * @throws Exception 请求异常
     */
    public static String sendGet(String url, String token) throws Exception {
        logger.info("发送GET请求: {}", url);

        CloseableHttpClient httpClient = null;
        CloseableHttpResponse response = null;

        try {
            // 创建GET请求
            HttpGet httpGet = new HttpGet(url);

            if (token != null && !token.isEmpty()) {
                httpGet.setHeader("token", token);
            }

            // 获取HttpClient实例
            httpClient = getHttpClient();

            // 执行请求
            response = httpClient.execute(httpGet);

            int statusCode = response.getStatusLine().getStatusCode();
            String body = org.apache.http.util.EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);

            if (statusCode != 200) {
                logger.error("GET请求失败，状态码: {}, 响应: {}", statusCode, body);
                throw new RuntimeException("GET请求失败，HTTP状态码：" + statusCode);
            }

            logger.info("GET请求成功，响应长度: {}", body.length());
            return body;

        } catch (Exception e) {
            logger.error("GET请求失败: {}", e.getMessage(), e);
            throw e;
        } finally {
            // 确保资源被正确关闭
            if (response != null) {
                try {
                    response.close();
                } catch (IOException e) {
                    logger.error("关闭响应失败", e);
                }
            }
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭HttpClient失败", e);
                }
            }
        }
    }

    /**
     * 发送POST请求（JSON格式）
     *
     * @param url    请求URL
     * @param token  用户token（可为null）
     * @param params 请求参数
     * @return 响应字符串
     * @throws Exception 请求异常
     */
    public static String sendPost(String url, String token, Map<String, Object> params) throws Exception {
        logger.info("发送POST请求: {}", url);

        CloseableHttpClient httpClient = null;
        CloseableHttpResponse response = null;

        try {
            String jsonBody = params != null ? objectMapper.writeValueAsString(params) : "{}";

            // 创建POST请求
            HttpPost httpPost = new HttpPost(url);
            httpPost.setHeader("Content-Type", "application/json");
            httpPost.setEntity(new StringEntity(jsonBody, StandardCharsets.UTF_8));

            if (token != null && !token.isEmpty()) {
                httpPost.setHeader("token", token);
            }

            // 获取HttpClient实例
            httpClient = getHttpClient();

            // 执行请求
            response = httpClient.execute(httpPost);

            int statusCode = response.getStatusLine().getStatusCode();
            String body = org.apache.http.util.EntityUtils.toString(response.getEntity(), StandardCharsets.UTF_8);

            if (statusCode != 200) {
                logger.error("POST请求失败，状态码: {}, 响应: {}", statusCode, body);
                throw new RuntimeException("POST请求失败，HTTP状态码：" + statusCode);
            }

            logger.info("POST请求成功，响应长度: {}", body.length());
            return body;

        } catch (Exception e) {
            logger.error("POST请求失败: {}", e.getMessage(), e);
            throw e;
        } finally {
            // 确保资源被正确关闭
            if (response != null) {
                try {
                    response.close();
                } catch (IOException e) {
                    logger.error("关闭响应失败", e);
                }
            }
            if (httpClient != null) {
                try {
                    httpClient.close();
                } catch (IOException e) {
                    logger.error("关闭HttpClient失败", e);
                }
            }
        }
    }

    /**
     * 将输入流保存到文件
     *
     * @param inputStream 输入流
     * @param filePath    文件路径
     * @return 文件大小（字节数）
     * @throws IOException IO异常
     */
    private static long saveToFile(InputStream inputStream, Path filePath) throws IOException {
        long totalBytes = 0;
        try (FileOutputStream outputStream = new FileOutputStream(filePath.toFile())) {
            byte[] buffer = new byte[8192];
            int bytesRead;
            while ((bytesRead = inputStream.read(buffer)) != -1) {
                outputStream.write(buffer, 0, bytesRead);
                totalBytes += bytesRead;
            }
            outputStream.flush();
        } finally {
            if (inputStream != null) {
                try {
                    inputStream.close();
                } catch (IOException e) {
                    logger.error("关闭输入流失败", e);
                }
            }
        }
        return totalBytes;
    }

    /**
     * 从Content-Disposition头中提取文件名
     *
     * @param contentDisposition Content-Disposition头信息
     * @return 文件名
     */
    private static String extractFileName(String contentDisposition) {
        if (contentDisposition == null || contentDisposition.isEmpty()) {
            return null;
        }

        // 查找 filename= 或 filename*=
        int index = contentDisposition.indexOf("filename=");
        if (index == -1) {
            return null;
        }

        String fileName = contentDisposition.substring(index + 9);

        // 处理引号
        if (fileName.startsWith("\"")) {
            fileName = fileName.substring(1);
        }
        if (fileName.endsWith("\"")) {
            fileName = fileName.substring(0, fileName.length() - 1);
        }

        // URL解码
        try {
            fileName = URLDecoder.decode(fileName, StandardCharsets.UTF_8.name());
        } catch (Exception e) {
            logger.error("文件名解码失败: {}", e.getMessage());
        }

        return fileName;
    }

    /**
     * 关闭连接池（在应用关闭时调用）
     */
    public static void shutdown() {
        try {
            connectionManager.close();
            logger.info("HttpClient连接池已关闭");
        } catch (Exception e) {
            logger.error("关闭HttpClient连接池失败", e);
        }
    }
}
