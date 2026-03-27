const app = getApp();
const dataLoader = require('../../utils/dataLoader.js');
const { request, get, post } = require('../../utils/request.js');
const api = require('../../utils/api.js');
// P0-2: 统一从全局读取生产环境开关
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction

Page({
  data: {
    showLoginModal: false,
    pageTitle: '个人中心',
    userInfo: {},
    modalConfig: {},
    vipCard: null,
    stats: [],
    menuList: [],
    logoutText: '退出登录',
    showAuthModal: false,
    images: {},
    vipCardConfig: {},
    statsConfig: [],
    inviteConfig: {}
  },

  async onLoad(options) {
    const configInput = await dataLoader.loadConfig('system');
    this.setData({
      'modalConfig': configInput?.common?.modals ?? {}
    });
    await this.loadPageConfig();
    this.initData();
  },

  onUnload() {
    this.setData({
      showLoginModal: false,
      showAuthModal: false
    });
  },

  checkLogin() {
    if (!app.globalData.isLogin) {
      this.showLoginModal();
      return false;
    }
    return true;
  },

  showLoginModal() {
    this.setData({ showLoginModal: true });
  },
  
  onLoginSuccess() {
    console.log('页面监听到登录成功');
    this.initData();
  },
  
  onLoginCancel() {
    console.log('用户取消登录，返回首页');
    wx.reLaunch({
      url: '/pages/index/index'
    });
  },
  
  onLoginModalClose() {
    this.setData({ showLoginModal: false });
  },

  openAuthModal() {
    this.setData({ showAuthModal: true });
  },

  showAuthModal() {
    this.setData({ showAuthModal: true });
  },

  onAuthModalClose() {
    this.setData({ showAuthModal: false });
  },

  onAuthSuccess(e) {
    const { avatarUrl, nickName } = e.detail;
    this.updateUserInfo(avatarUrl, nickName);
  },

  getUserInfo() {
    if (!app.globalData.isProduction) {
      wx.showToast({ title: '测试环境：模拟获取头像昵称', icon: 'none' });
      this.updateUserInfo('/images/default-avatar.png', '测试用户');
      return;
    }

    wx.getUserProfile({
      desc: '用于完善会员资料',
      success: (res) => {
        const userInfo = res.userInfo;
        this.updateUserInfo(userInfo.avatarUrl, userInfo.nickName);
      },
      fail: (err) => {
        wx.showToast({ title: '授权失败，无法完善信息', icon: 'none' });
        console.log('用户拒绝授权：', err);
      }
    });
  },

  async updateUserInfo(avatarUrl, nickName) {
    const params = { avatar: avatarUrl, name: nickName };
    try {
      if (app.globalData.isProduction) {
        await post(api.MEMBER_UPDATE_URL, params);
      }
      wx.showToast({ title: app.globalData.isProduction ? '信息完善成功' : '体验环境：模拟信息完善成功', icon: 'success' });
      this.initData();
    } catch (e) {
      console.error('更新用户信息失败：', e);
      wx.showToast({ title: '信息更新失败', icon: 'none' });
    }
  },

  async initData() {
    // 防抖处理
    if (this._initDataTimer) clearTimeout(this._initDataTimer);
    
    this._initDataTimer = setTimeout(async () => {
      let res = null;

      try {
        if (app.globalData.isProduction) {
          // request.js 在 code=200 时直接 resolve(data), 所以 apiRes 本身就是 data 字段
          // 如果后端返回分页数据(带rows), request.js 会 resolve({total,rows,code})
          const apiRes = await post(api.MEMBER_INDEX_URL, {});
          if (apiRes) {
            // 兼容两种情况: 直接对象 or 分页包装 {rows, total, code}
            res = apiRes.rows || apiRes;
          } else {
            throw new Error('获取用户数据失败');
          }
        } else {
          res = {
            name: "Debug User",
            avatar: "https://yuyukid.com/images/default-avatar.jpg",
            vip: "Y",
            expireDay: "2099-12-31",
            totalNum: 100,
            days: 999,
            shareNum: 10,
            isPromoter: true,
            canInvite: true
          };
        }
      } catch (e) {
        console.error('[Member] 数据加载失败:', e);
        wx.showToast({ title: '数据拉取异常', icon: 'none' });
        return;
      }

      if (!res) return;

      const userName = res?.name ?? '游客';
      const userAvatar = res?.avatar ?? 'https://yuyukid.com/images/default-avatar.jpg';
      const isPromoter = res?.isPromoter ?? false;
      const canInvite = res?.canInvite ?? false;

      this.setData({
        userInfo: { name: userName, avatar: userAvatar }
      });

      this.filterMenu(isPromoter); 

      const { vipCardConfig, statsConfig } = this.data;

      const vipCardData = {
        title: vipCardConfig?.title ?? '高级会员',
        btnText: vipCardConfig?.btnText ?? '立即续费',
      };

      if (res?.vip === 'Y') {
        vipCardData.status = vipCardConfig?.statusActive ?? '生效中';
        vipCardData.expiry = (vipCardConfig?.expiryPrefix ?? "有效期至：") + (res?.expireDay ?? '');
      } else {
        vipCardData.status = vipCardConfig?.statusInactive ?? '未开通';
        vipCardData.expiry = "";
      }
      this.setData({ vipCard: vipCardData });
      
      let statsData = [];
      if (statsConfig && statsConfig.length > 0) {
          statsData = statsConfig.map(item => ({
              value: res[item.key] ?? 0,
              label: item.label
          }));
      } else {
          statsData = [
              { value: res?.totalNum ?? 0, label: "已做计划" },
              { value: res?.days ?? 0, label: "剩余天数" },
              { value: res?.shareNum ?? 0, label: "已分享" }
          ];
      }
      this.setData({ stats: statsData });

      if (this.data.inviteConfig) {
        this.setData({
          'inviteConfig.show': canInvite
        });
      }
    }, 300);
  },

  async loadPageConfig() {
    try {
      const data = await dataLoader.loadConfig('member');
      this.setData({
        pageTitle: data?.headerTitle ?? data?.pageTitle ?? '个人中心',
        menuList: data?.menuList ?? [],
        fullMenuList: data?.menuList ?? [], 
        logoutText: data?.logoutText ?? '退出登录',
        images: data?.images ?? {},
        vipCardConfig: data?.vipCardConfig ?? {},
        statsConfig: data?.statsConfig ?? [],
        inviteConfig: data?.inviteConfig ?? null
      });
      wx.setNavigationBarTitle({
        title: this.data.pageTitle,
      });
    } catch (e) {
      console.error(e);
    }
  },

  filterMenu(isPromoter) {
    const fullMenus = this.data.fullMenuList ?? [];
    if (!fullMenus.length) return;
    
    let menus = fullMenus;
    if (!isPromoter) {
      menus = menus.filter(item => item.role !== 'promoter');
    }
    this.setData({ menuList: menus });
  },

  goToRecharge() {
    if (!this.checkLogin()) return;
    wx.navigateTo({
      url: '/pages/recharge/recharge'
    });
  },

  goToInvite() {
    if (!this.checkLogin()) return;
    const { inviteConfig } = this.data;
    if (inviteConfig?.link) {
      wx.navigateTo({
        url: inviteConfig.link
      });
    }
  },

  handleMenuClick(e) {
    const item = e.currentTarget.dataset.item;
    if (!item) return;

    if (item.action === 'contact') {
      wx.showModal({
        title: '联系',
        content: item.actionData || '',
        showCancel: false
      });
    } else if (item.link) {
      if (item.link.startsWith('/pages/')) {
        wx.navigateTo({
          url: item.link
        });
      } else {
        wx.showToast({
          title: '即将上线',
          icon: 'none'
        });
      }
    }
  },

  handleLogout() {
    this.logoutHandler();
  },

  async logoutHandler() {
    try {
      if (app.globalData.isProduction) await post(api.LOGOUT_URL, {});
    } catch (err) {
      console.error('Logout failed:', err);
    } finally {
      wx.removeStorageSync('token');
      app.globalData.token = "";
      app.globalData.isLogin = false;
      wx.showToast({ title: app.globalData.isProduction ? '已退出登录' : '体验环境：安全退出', icon: 'success' });
      this.goToHome();
    }
  },

  goToSettings() {
   wx.navigateTo({
     url: '/pages/settings/settings',
   });
  },

  goToHome() {
    wx.reLaunch({
      url: '/pages/index/index',
    });
  },

  onReady(){
    app.globalData.isLoginModalShow = false;
  }
});
