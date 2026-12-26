// 统一缓存前缀；环境变量缺失时给默认值，避免 key 变成 "undefinedxxx"
const keyPre = import.meta.env.VITE_CACHE_PREFIX || 'xx_';

function getStorage(type) {
    try {
        return type === 'session' ? window.sessionStorage : window.localStorage;
    } catch (e) {
        return null;
    }
}

function setRaw(type, key, value) {
    const storage = getStorage(type);
    if (!storage || key == null || value == null) {
        return;
    }
    try {
        storage.setItem(keyPre + key, String(value));
    } catch (e) {
        console.warn('[cache] 写入失败:', key, e);
    }
}

function getRaw(type, key) {
    const storage = getStorage(type);
    if (!storage || key == null) {
        return null;
    }
    try {
        return storage.getItem(keyPre + key);
    } catch (e) {
        console.warn('[cache] 读取失败:', key, e);
        return null;
    }
}

function removeRaw(type, key) {
    const storage = getStorage(type);
    if (!storage || key == null) {
        return;
    }
    try {
        storage.removeItem(keyPre + key);
    } catch (e) {
        console.warn('[cache] 删除失败:', key, e);
    }
}

function setJsonRaw(type, key, value) {
    if (value == null) {
        return;
    }
    try {
        setRaw(type, key, JSON.stringify(value));
    } catch (e) {
        console.warn('[cache] JSON 序列化失败:', key, e);
    }
}

function getJsonRaw(type, key) {
    const str = getRaw(type, key);
    if (str == null || str === '') {
        return null;
    }
    try {
        return JSON.parse(str);
    } catch (e) {
        console.warn('[cache] JSON 解析失败，已清理脏数据:', key, e);
        removeRaw(type, key);
        return null;
    }
}

// 会话级缓存（sessionStorage）：随标签页关闭失效，仅当前标签页可见
const sessionCache = {
    set(key, value) {
        setRaw('session', key, value);
    },
    get(key) {
        return getRaw('session', key);
    },
    setJson(key, jsonValue) {
        setJsonRaw('session', key, jsonValue);
    },
    getJson(key) {
        return getJsonRaw('session', key);
    },
    remove(key) {
        removeRaw('session', key);
    }
};

// 持久缓存（localStorage）：跨标签页共享、重启浏览器后仍保留，仅存非敏感偏好
const localCache = {
    set(key, value) {
        setRaw('local', key, value);
    },
    get(key) {
        return getRaw('local', key);
    },
    setJson(key, jsonValue) {
        setJsonRaw('local', key, jsonValue);
    },
    getJson(key) {
        return getJsonRaw('local', key);
    },
    remove(key) {
        removeRaw('local', key);
    }
};

export default {
    prefix: keyPre,
    /**
     * 会话级缓存（sessionStorage）：pre_request
     */
    session: sessionCache,
    /**
     * 本地持久缓存（localStorage）：token、user、collapsed、account、password
     */
    local: localCache
};
