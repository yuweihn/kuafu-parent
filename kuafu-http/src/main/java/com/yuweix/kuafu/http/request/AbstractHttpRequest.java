package com.yuweix.kuafu.http.request;


import com.yuweix.kuafu.core.serialize.JsonUtil;
import com.yuweix.kuafu.http.CallbackResponseHandler;
import com.yuweix.kuafu.http.DefaultHttpDelete;
import com.yuweix.kuafu.http.HttpMethod;
import com.yuweix.kuafu.http.JsonParser;
import com.yuweix.kuafu.http.response.ErrorHttpResponse;
import com.yuweix.kuafu.http.response.HttpResponse;
import com.yuweix.kuafu.http.ssl.TrustAllSslSocketFactory;
import com.yuweix.kuafu.http.strategy.connect.KeepAliveStrategy;
import com.yuweix.kuafu.http.strategy.redirect.NeedRedirectStrategy;
import com.yuweix.kuafu.http.strategy.retry.NeedRetryHandler;
import jakarta.servlet.http.Cookie;
import org.apache.http.Header;
import org.apache.http.HttpStatus;
import org.apache.http.client.HttpClient;
import org.apache.http.client.HttpRequestRetryHandler;
import org.apache.http.client.RedirectStrategy;
import org.apache.http.client.config.RequestConfig;
import org.apache.http.client.methods.HttpEntityEnclosingRequestBase;
import org.apache.http.client.methods.HttpPost;
import org.apache.http.client.methods.HttpPut;
import org.apache.http.client.methods.HttpRequestBase;
import org.apache.http.client.protocol.HttpClientContext;
import org.apache.http.config.Registry;
import org.apache.http.config.RegistryBuilder;
import org.apache.http.conn.socket.ConnectionSocketFactory;
import org.apache.http.conn.socket.LayeredConnectionSocketFactory;
import org.apache.http.conn.socket.PlainConnectionSocketFactory;
import org.apache.http.entity.ContentType;
import org.apache.http.impl.client.BasicCookieStore;
import org.apache.http.impl.client.CloseableHttpClient;
import org.apache.http.impl.client.HttpClientBuilder;
import org.apache.http.impl.client.HttpClients;
import org.apache.http.impl.conn.PoolingHttpClientConnectionManager;
import org.apache.http.message.BasicHeader;
import org.apache.http.protocol.BasicHttpContext;
import org.apache.http.protocol.HTTP;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.lang.reflect.Array;
import java.lang.reflect.Type;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.Collectors;


/**
 * @author yuwei
 */
public abstract class AbstractHttpRequest<T extends AbstractHttpRequest<T>> implements HttpRequest {
    private static final Logger log = LoggerFactory.getLogger(AbstractHttpRequest.class);

    private HttpRequestBase httpRequest;
    private String url;
    private HttpMethod method;
    private Class<?> responseTypeClass;
    private Type responseType;
    private List<Cookie> cookieList;
    private List<Header> headerList;
    private RequestConfig requestConfig;
    private String charset;
    private JsonParser jsonParser;
    private HttpClient httpClient;


    private static final JsonParser DEFAULT_JSON_PARSER = new JsonParser() {
        @Override
        public String toJson(Object obj) {
            return JsonUtil.toJson(obj);
        }

        @Override
        public <V> V toObject(String text, Type type) {
            return JsonUtil.toObject(text, type);
        }

        @Override
        public <V> V toObject(String text, Class<V> clz) {
            return JsonUtil.toObject(text, clz);
        }
    };

    /**
     * 日志中允许打印的最大响应体字符数，超出部分截断
     */
    private static final int MAX_LOG_BODY_CHARS = 2000;

    /**
     * 集合/Map/数组元素个数超过该值时不再序列化，只打印类型与数量
     */
    private static final int MAX_LOG_BODY_ELEMENTS = 100;

    /**
     * 默认HttpClient单例，为null且未被关闭时按需创建
     */
    private static final AtomicReference<CloseableHttpClient> DEFAULT_HTTP_CLIENT_REF = new AtomicReference<>();

    /**
     * 默认HttpClient生命周期锁：创建、设置、释放串行化
     */
    private static final Object DEFAULT_HTTP_CLIENT_LOCK = new Object();

    /**
     * 当前默认HttpClient是否由本类创建，只有本类创建的实例才由本类负责关闭
     */
    private static boolean defaultHttpClientOwned = false;

    /**
     * 默认HttpClient是否已释放。释放后不再自动重建，避免在JVM退出或容器销毁阶段
     * 又创建出无人关闭的连接池
     */
    private static boolean defaultHttpClientClosed = false;

    /**
     * 本类注册的关闭钩子，释放时移除，避免ClassLoader无法回收、热部署时钩子累积
     */
    private static volatile Thread defaultHttpClientShutdownHook;


    protected AbstractHttpRequest() {
        this.responseTypeClass = String.class;
        this.jsonParser = DEFAULT_JSON_PARSER;
    }

    protected void setHttpRequest(HttpRequestBase httpRequest) {
        this.httpRequest = httpRequest;
    }


    @SuppressWarnings("unchecked")
    public T url(String url) {
        this.url = url;
        return (T) this;
    }
    public String getUrl() {
        return url;
    }

    @SuppressWarnings("unchecked")
    public T method(HttpMethod method) {
        this.method = method;
        return (T) this;
    }
    public HttpMethod getMethod() {
        return method;
    }

    @SuppressWarnings("unchecked")
    public T responseType(Class<?> responseTypeClass) {
        this.responseTypeClass = responseTypeClass;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public T responseType(Type responseType) {
        this.responseType = responseType;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public T cookieList(List<Cookie> cookieList) {
        this.cookieList = cookieList;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public T headerList(List<Header> headerList) {
        this.headerList = headerList;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public T requestConfig(RequestConfig requestConfig) {
        this.requestConfig = requestConfig;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public T charset(String charset) {
        this.charset = charset;
        return (T) this;
    }
    public String getCharset() {
        return charset;
    }

    @SuppressWarnings("unchecked")
    public T jsonParser(JsonParser jsonParser) {
        this.jsonParser = jsonParser;
        return (T) this;
    }

    @SuppressWarnings("unchecked")
    public T httpClient(HttpClient httpClient) {
        this.httpClient = httpClient;
        return (T) this;
    }

    protected ContentType getHeaderContentType() {
        return null;
    }

    protected HttpEntityEnclosingRequestBase createHttpRequest() {
        HttpEntityEnclosingRequestBase requestBase = null;
        if (HttpMethod.POST.equals(method)) {
            requestBase = new HttpPost(url);
        } else if (HttpMethod.PUT.equals(method)) {
            requestBase = new HttpPut(url);
        } else if (HttpMethod.DELETE.equals(method)) {
            requestBase = new DefaultHttpDelete(url);
        } else {
            requestBase = new HttpPost(url);
        }
        return requestBase;
    }

    protected <B>HttpResponse<B> doExecute() {
        if (requestConfig != null) {
            httpRequest.setConfig(requestConfig);
        }
        /**
         * header
         */
        ContentType hct = getHeaderContentType();
        if (hct != null) {
            httpRequest.setHeader(new BasicHeader(HTTP.CONTENT_TYPE, hct.toString()));
        }
        if (headerList != null && headerList.size() > 0) {
            for (Header header: headerList) {
                httpRequest.setHeader(header);
            }
        }
        /**
         * cookie
         */
        if (cookieList != null && cookieList.size() > 0) {
            String cookieStr = cookieList.stream()
                    .map(c -> c.getName() + "=" + c.getValue())
                    .collect(Collectors.joining(";"));
            httpRequest.setHeader("Cookie", cookieStr);
        }
        /**
         * context
         */
        HttpClientContext context = new HttpClientContext(new BasicHttpContext());
        context.setCookieStore(new BasicCookieStore());

        HttpClient client = this.httpClient;
        if (client == null) {
            client = getDefaultHttpClient();
        }

        CallbackResponseHandler<B> handler = CallbackResponseHandler.<B>create()
                .responseType(responseTypeClass)
                .responseType(responseType)
                .context(context)
                .charset(charset)
                .jsonParser(jsonParser);
        HttpResponse<B> resp = null;
        long startTime = System.currentTimeMillis();
        try {
            log.info("Http请求开始, url: {}, method: {}", url, method);
            resp = client.execute(httpRequest, handler, context);
            return resp;
        } catch (Exception ex) {
            log.error("HttpClient.execute失败, Error: {}", ex.getMessage(), ex);
            return new ErrorHttpResponse<>(HttpStatus.SC_INTERNAL_SERVER_ERROR, ex.toString());
        } finally {
            long endTime = System.currentTimeMillis();
            if (log.isInfoEnabled()) {
                try {
                    log.info("Http请求结束, url: {}, method: {}, status: {}, body: {}, 耗时: {}ms", url, method
                            , resp == null ? "" : resp.getStatus()
                            , resp == null ? "" : buildLogBody(resp.getBody())
                            , endTime - startTime);
                } catch (Throwable ex) {
                    log.error("Http请求日志打印失败, url: {}, Error: {}", url, ex.toString());
                }
            }
        }
    }

    /**
     * 构造用于日志输出的响应体：二进制只打印长度，超大集合只打印数量，文本类截断，序列化异常不影响主流程
     */
    private String buildLogBody(Object body) {
        if (body == null) {
            return "";
        }
        try {
            if (body instanceof byte[]) {
                return "<binary length=" + ((byte[]) body).length + ">";
            }
            int size = elementSize(body);
            if (size > MAX_LOG_BODY_ELEMENTS) {
                return "<" + body.getClass().getSimpleName() + " size=" + size + ">";
            }
            String text = body instanceof CharSequence ? body.toString() : jsonParser.toJson(body);
            if (text == null) {
                return "";
            }
            if (text.length() > MAX_LOG_BODY_CHARS) {
                return text.substring(0, MAX_LOG_BODY_CHARS) + "...<truncated, totalLength=" + text.length() + ">";
            }
            return text;
        } catch (Throwable ex) {
            return "<serialize failed: " + ex.getClass().getSimpleName() + ">";
        }
    }

    /**
     * 获取集合/Map/数组的元素个数，非容器类型返回 -1
     */
    private static int elementSize(Object body) {
        if (body instanceof Collection) {
            return ((Collection<?>) body).size();
        }
        if (body instanceof Map) {
            return ((Map<?, ?>) body).size();
        }
        if (body.getClass().isArray()) {
            return Array.getLength(body);
        }
        return -1;
    }

    /**
     * 获取默认的HttpClient（单例）。优先使用外部设置的实例，否则按需创建并归本类所有
     */
    private static CloseableHttpClient getDefaultHttpClient() {
        CloseableHttpClient client = DEFAULT_HTTP_CLIENT_REF.get();
        if (client != null) {
            return client;
        }
        synchronized (DEFAULT_HTTP_CLIENT_LOCK) {
            client = DEFAULT_HTTP_CLIENT_REF.get();
            if (client != null) {
                return client;
            }
            if (defaultHttpClientClosed) {
                throw new IllegalStateException("默认的HttpClient已关闭，请通过 httpClient(...) 指定客户端"
                        + "，或先调用 setDefaultHttpClient(...) 重新设置");
            }
            client = createDefaultHttpClient();
            defaultHttpClientOwned = true;
            DEFAULT_HTTP_CLIENT_REF.set(client);
            registerDefaultHttpClientShutdownHook();
            return client;
        }
    }
    private static CloseableHttpClient createDefaultHttpClient() {
        log.info("创建默认的HttpClient开始");
        RequestConfig defaultRequestConfig = RequestConfig.custom()
                .setConnectionRequestTimeout(3000)
                .setConnectTimeout(3000)
                .setSocketTimeout(10000)
                .build();

        KeepAliveStrategy keepAliveStrategy = new KeepAliveStrategy();
        HttpRequestRetryHandler retryHandler = new NeedRetryHandler(3);
        RedirectStrategy redirectStrategy = new NeedRedirectStrategy();

        LayeredConnectionSocketFactory sslSocketFactory = new TrustAllSslSocketFactory();
        Registry<ConnectionSocketFactory> registry = RegistryBuilder.<ConnectionSocketFactory>create()
                .register("https", sslSocketFactory)
                .register("http", PlainConnectionSocketFactory.INSTANCE)
                .build();
        PoolingHttpClientConnectionManager connectionManager = new PoolingHttpClientConnectionManager(registry);
        connectionManager.setMaxTotal(200);
        connectionManager.setDefaultMaxPerRoute(50);
        connectionManager.setValidateAfterInactivity(5000);

        HttpClientBuilder builder = HttpClients.custom()
                .setDefaultRequestConfig(defaultRequestConfig)
                .setKeepAliveStrategy(keepAliveStrategy)
                .setRetryHandler(retryHandler)
                .setRedirectStrategy(redirectStrategy)
                .setConnectionManager(connectionManager)
                .evictExpiredConnections()
                .evictIdleConnections(30000, TimeUnit.MILLISECONDS);
        CloseableHttpClient httpClient = builder.build();
        log.info("创建默认的HttpClient结束");
        return httpClient;
    }

    /**
     * 关闭并释放默认的HttpClient，幂等。由本类创建的实例会被关闭，外部设置的实例只解除引用。
     * 释放后不再自动重建，需要继续使用请调用 setDefaultHttpClient(...)
     */
    public static void shutdownDefaultHttpClient() {
        CloseableHttpClient client;
        boolean owned;
        synchronized (DEFAULT_HTTP_CLIENT_LOCK) {
            client = DEFAULT_HTTP_CLIENT_REF.getAndSet(null);
            owned = defaultHttpClientOwned;
            defaultHttpClientOwned = false;
            defaultHttpClientClosed = true;
        }
        removeDefaultHttpClientShutdownHook();
        if (client != null && owned) {
            closeDefaultHttpClient(client);
        }
    }

    private static void closeDefaultHttpClient(CloseableHttpClient client) {
        try {
            client.close();
        } catch (Exception ex) {
            log.error("关闭默认HttpClient失败, Error: {}", ex.getMessage(), ex);
        }
    }

    /**
     * 只在创建了归本类所有的默认HttpClient后才注册关闭钩子，
     * 并在释放时移除，避免ClassLoader无法回收、热部署时钩子累积
     */
    private static void registerDefaultHttpClientShutdownHook() {
        if (defaultHttpClientShutdownHook != null) {
            return;
        }
        Thread hook = new Thread(AbstractHttpRequest::shutdownDefaultHttpClient, "default-http-client-shutdown");
        hook.setDaemon(true);
        try {
            Runtime.getRuntime().addShutdownHook(hook);
            defaultHttpClientShutdownHook = hook;
        } catch (IllegalStateException ex) {
            log.error("注册默认HttpClient关闭钩子失败, Error: {}", ex.getMessage());
        }
    }

    private static void removeDefaultHttpClientShutdownHook() {
        Thread hook = defaultHttpClientShutdownHook;
        defaultHttpClientShutdownHook = null;
        if (hook == null) {
            return;
        }
        try {
            Runtime.getRuntime().removeShutdownHook(hook);
        } catch (IllegalStateException ex) {
            // JVM正在关闭，钩子已执行或正在执行
            log.error("移除默认HttpClient关闭钩子失败, Error: {}", ex.getMessage());
        }
    }
}
