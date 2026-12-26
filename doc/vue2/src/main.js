import Vue from 'vue';
import ElementUI from 'element-ui';
import 'element-ui/lib/theme-chalk/index.css';
import App from './App.vue';
import store from './vuex/store';
import Vuex from 'vuex';
//import NProgress from 'nprogress';
//import 'nprogress/nprogress.css';
import {router} from './basic.routes';
//import Mock from './mock'
import '@/assets/css/index.scss';
//Mock.bootstrap();
import 'font-awesome/css/font-awesome.min.css';
import axios from 'axios';
import md5 from 'js-md5';
import global from './assets/js/global';
import date from './assets/js/date';
import util from './assets/js/util';
import cache from './assets/js/cache';
import session from './assets/js/session';
import './assets/js/dialog.drag';
import './assets/js/has.permission';
import 'virtual:svg-icons-register';
import './assets/svg/index.js';
import settings from './settings';
import './permission';
import './interceptor';
import fileDownload from "js-file-download";
import SaveAsDialog from './views/components/SaveAsDialog';


//Vue.use(ElementUI);
Vue.use(ElementUI, {size: 'small', zIndex: 1005});
Vue.use(Vuex);
Vue.component('save-as-dialog', SaveAsDialog);
Vue.prototype.settings = settings;
Vue.prototype.$axios = axios;
Vue.prototype.$global = global;
Vue.prototype.$cache = cache;
Vue.prototype.$session = session;

// 同源其他标签页登出时，同步清理本标签页会话并跳登录
session.bindLogoutSync(() => {
    location.href = './';
});
Vue.prototype.$md5 = md5;
Vue.prototype.$date = date;
Vue.prototype.$util = util;
Vue.prototype.resetForm = util.resetForm;
Vue.prototype.$fileDownload = fileDownload;
Vue.prototype.removeDynamicLoaded = () => {
    store.dispatch('RemoveDynamicMenuLoaded');
    store.dispatch('RemoveDynamicButtonLoaded');
}

axios.defaults.withCredentials = true;


new Vue({
    //el: '#app',
    //template: '<App/>',
    router,
    store,
    //components: { App }
    render: h => h(App)
}).$mount('#app');
