// 获取小程序全局实例
const app = getApp();
const {
  buildRetryQueueItem,
  enqueueRetryItem,
  shouldEnqueueGlobalRetry
} = require('./retryQueue.js');


const request = (options) => {
  // 默认配置
  const defaultOptions = {
    method: 'GET',
    data: {},
    showLoading: true,
    timeout: 10000,
    header: {
      'App-id':app.globalData.appId,
      'content-type': 'application/json',
      // 若有token，从全局获取并添加到请求头
      'token': app.globalData.token || ""
    }
  };

  // 合并配置
  const finalOptions = { ...defaultOptions, ...options };

  // 显示加载中
  if (finalOptions.showLoading) {
    wx.showLoading({ title: '加载中...', mask: true });
  }

  return new Promise((resolve, reject) => {

    wx.request({
      url: app.globalData.baseUrl + finalOptions.url, // 拼接基础域名
      method: finalOptions.method,
      data: finalOptions.data,
      header: finalOptions.header,
      success: (res) => {
        // 关闭加载中
        if (finalOptions.showLoading) wx.hideLoading();

        // 获取接口返回的状态码
        const { code, data, msg, total, rows } = res.data;

        // 状态码判断逻辑（根据你的实际业务调整code值）
        switch (code) {
          case 200: // 请求成功
            if(rows !=null){
              resolve({total:total,rows:rows,code:code});
            }else{
              resolve(data);
            }
          
            break;
          case 401: // 未登录
            // 如果是测试环境不联调微信真实接口，不去静默 login，直接调起 mock 登录弹窗
            if (!app.globalData.isProduction) {
              showLoginModal();
              reject({ code, msg: '测试未登录(401)' });
              break;
            }
            // C-P1-3: 尝试静默刷新 token (V1 简化: 直接重新 wx.login 获取新 token)
            if (!options._isRetry) {
              wx.login({
                success: (loginRes) => {
                  if (loginRes.code) {
                    // 尝试用 code 换取新 token
                    wx.request({
                      url: app.globalData.baseUrl + '/common/xcx/login',
                      method: 'POST',
                      data: { code: loginRes.code },
                      success: (refreshRes) => {
                        if (refreshRes.data && refreshRes.data.code === 200 && refreshRes.data.data && refreshRes.data.data.token) {
                          app.globalData.token = refreshRes.data.data.token;
                          app.globalData.isLogin = true;
                          wx.setStorageSync('token', refreshRes.data.data.token);
                          // 用新 token 重试原请求
                          const retryOptions = { ...options, _isRetry: true, header: { ...options.header, token: refreshRes.data.data.token } };
                          request(retryOptions).then(resolve).catch(reject);
                          return;
                        }
                        showLoginModal();
                        reject({ code, msg: '请先登录' });
                      },
                      fail: () => {
                        showLoginModal();
                        reject({ code, msg: '请先登录' });
                      }
                    });
                  } else {
                    showLoginModal();
                    reject({ code, msg: '请先登录' });
                  }
                },
                fail: () => {
                  showLoginModal();
                  reject({ code, msg: '请先登录' });
                }
              });
            } else {
              showLoginModal();
              reject({ code, msg: '请先登录' });
            }
            break;
          case 403: // 无权限
            showLoginModal(); // 弹出登录弹窗
            reject({ code, msg: '请先登录' });
            break;
          case 404: // C-P1-2 修复: 404 是资源不存在, 不应删除 token
            reject({ code, msg: msg || '资源不存在' });
            break;
          case 204: // 非会员（可选）
            showUpgradeModal();
            // wx.showToast({ title: '请开通会员后操作', icon: 'none' });
            reject({ code, msg: '非会员权限' });
            break;
            case 205: // 非会员（可选）
            showAuthModal();
            reject({ code, msg: '绑定会员' });
            break;
          case 500: // 服务器错误
            wx.showToast({ title: msg || '服务器错误', icon: 'none' });
            reject({ code, msg });
            break;
          default: // 其他错误
            wx.showToast({ title: msg || '请求失败', icon: 'none' });
            reject({ code, msg });
            break;
        }
      },
      fail: (err) => {
        // 关闭加载中
        if (finalOptions.showLoading) wx.hideLoading();

        // C-P1-1: 离线重试队列 — POST /api/study/submit 和 /api/study/submitBatch 失败时入队
        if (shouldEnqueueGlobalRetry(finalOptions)) {
          try {
            const retryQueue = wx.getStorageSync('retryQueue') || [];
            const nextQueue = enqueueRetryItem(retryQueue, buildRetryQueueItem(finalOptions));
            wx.setStorageSync('retryQueue', nextQueue);
            wx.showToast({ title: '已保存，网络恢复后自动同步', icon: 'none' });
          } catch (e) {
            console.error('[RetryQueue] 入队失败:', e);
            wx.showToast({ title: '网络异常', icon: 'none' });
          }
        } else {
          wx.showToast({ title: '网络异常', icon: 'none' });
        }

        reject(err);
      }
    });
  });
};

/**
 * 显示登录弹窗（核心：唤起自定义登录组件）
 */
const showLoginModal = () => {
  // 防止多次弹出
  if (app.globalData.isLoginModalShow) return;
  app.globalData.isLoginModalShow = true;

  // 获取当前页面实例，调用页面中的登录弹窗显示方法
  const pages = getCurrentPages();
  const currentPage = pages[pages.length - 1];

  // 调用页面中定义的显示登录弹窗的方法
  if (currentPage.showLoginModal) {
    currentPage.showLoginModal();
  } else {
    wx.showToast({ title: '页面未配置登录弹窗', icon: 'none' });
    app.globalData.isLoginModalShow = false;
  }
};

const showUpgradeModal = () => {
  // 防止多次弹出
  if (app.globalData.isUpgradeModalShow) return;
  app.globalData.isUpgradeModalShow = true;
  const pages = getCurrentPages();
  const currentPage = pages[pages.length - 1];

  if (currentPage.showUpgradeModal) {
    currentPage.showUpgradeModal();
  } else {
    wx.showToast({ title: '页面未配置升级弹窗', icon: 'none' });
    app.globalData.isUpgradeModalShow = false;
  }
};

const showAuthModal = () => {
  // 防止多次弹出 (P1-8: 修复防重入标识，应使用 isAuthModalShow 而非 isUpgradeModalShow)
  if (app.globalData.isAuthModalShow) return;
  app.globalData.isAuthModalShow = true;
  const pages = getCurrentPages();
  const currentPage = pages[pages.length - 1];

  if (currentPage.showAuthModal) {
    currentPage.showAuthModal();
  } else {
    wx.showToast({ title: '页面未配置授权弹窗', icon: 'none' });
    app.globalData.isAuthModalShow = false;
  }
};

// 导出请求方法
module.exports = {
  request,
  get: (url, data, options = {}) => request({ url, data, method: 'GET', ...options }),
  post: (url, data, options = {}) => request({ url, data, method: 'POST', ...options })
};