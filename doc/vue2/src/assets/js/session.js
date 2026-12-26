import cache from './cache';

// 按项目约定：token 与 user 存 localStorage，同源跨标签页共享，刷新与重开浏览器后保持登录
const logoutSignalKey = cache.prefix + 'logout_signal';

function clearAuthState() {
    cache.local.remove('user');
    cache.local.remove('token');
}

export default {
    putUser(user) {
        if (user == null) {
            return;
        }
        cache.local.setJson('user', user);
    },
    getUser() {
        const user = cache.local.getJson('user');
        return user && typeof user === 'object' && !Array.isArray(user) ? user : null;
    },
    removeUser() {
        cache.local.remove('user');
    },

    putToken(token) {
        if (token == null || token === '' || token === 'undefined') {
            return;
        }
        cache.local.set('token', String(token));
    },
    getToken() {
        const token = cache.local.get('token');
        return token && token !== 'undefined' ? token : null;
    },
    removeToken() {
        cache.local.remove('token');
    },

    /** 统一清理登录态；默认广播登出信号，通知同源其他标签页同步退出 */
    clearAuth(options = {}) {
        clearAuthState();
        if (!options.silent) {
            cache.local.set('logout_signal', String(Date.now()));
        }
    },

    /** 监听其他标签页的登出广播；只清理当前标签页，不再次广播 */
    bindLogoutSync(onLogout) {
        window.addEventListener('storage', (event) => {
            if (event.key !== logoutSignalKey || !event.newValue) {
                return;
            }
            clearAuthState();
            if (typeof onLogout === 'function') {
                onLogout();
            }
        });
    }
};
