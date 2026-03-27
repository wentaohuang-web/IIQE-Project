const dataLoader = require('../../utils/dataLoader.js');

Page({
  data: {
    pageData: {}
  },

  onLoad: async function (options) {
    // 使用 dataLoader 加载关于配置
    const config = await dataLoader.loadConfig('about');
    
    if (config) {
      this.setData({
        pageData: config
      });
      
      // 设置导航栏标题
      const title = config.headerTitle || config.pageTitle;
      if (title) {
        wx.setNavigationBarTitle({
          title: title
        });
      }
    }
  },

  onCopyTap: function (e) {
    const value = e.currentTarget.dataset.value;
    wx.setClipboardData({
      data: value,
      success: () => {
        wx.showToast({
          title: '复制成功',
          icon: 'success'
        });
      }
    });
  },

  onShareAppMessage: function () {
    return {
      title: this.data.pageData.pageTitle || '关于我们',
      path: '/pages/about/about'
    };
  }
});