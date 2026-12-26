import axios from 'axios';
import md5 from 'js-md5';
import { Message } from 'element-ui';
import global from './assets/js/global';
import session from './assets/js/session';

// 拦截器与页面 catch 可能对同一次错误各弹一次，相同文案 1.5s 内只显示一次
let lastErr = { msg: '', time: 0 };
const rawError = Message.error;
Message.error = function (msg) {
    const now = Date.now();
    if (msg === lastErr.msg && now - lastErr.time < 1500) return;
    lastErr = { msg, time: now };
    return rawError.call(Message, msg);
};

// ==================== 请求拦截器 ====================
axios.interceptors.request.use(
    (config) => {
        const key = global.signKey;
        const secret = global.signSecret;
        const timestamp = new Date().getTime();
        const sign = md5(`key=${key}&secret=${secret}&timestamp=${timestamp}`);

        const token = session.getToken();

        // 适配 axios 1.x：直接操作 config.headers
        if (token) {
            config.headers[global.tokenHeaderName] = token;
        }
        config.headers['key'] = key;
        config.headers['timestamp'] = timestamp;
        config.headers['sign'] = sign;

        return config;
    },
    (error) => {
        return Promise.reject(error);
    }
);

let redirectingOnUnLogin = false;
function handleUnLogin() {
    session.clearAuth();
    if (!redirectingOnUnLogin) {
        redirectingOnUnLogin = true;
        location.href = './';
    }
}

// ==================== 响应拦截器 ====================
axios.interceptors.response.use(
    (response) => {
        // 后端自定义的登录过期码
        if (response.data && response.data.code === '1001') {
            handleUnLogin();
            return Promise.reject(new Error('登录已过期，请重新登录'));
        }
        return response;
    },
    (error) => {
        const status = error.response?.status;
        if (status === 401) {
            handleUnLogin();
        } else {
            const msg = error.response?.data?.msg
                || (status >= 500 && '服务器错误，请稍后重试')
                || (status === 403 && '无权访问该资源')
                || (error.request && '网络请求失败，请检查网络连接')
                || error.message
                || '请求配置出错';
            Message.error(msg);
            error.message = msg;
        }
        return Promise.reject(error);
    }
);
