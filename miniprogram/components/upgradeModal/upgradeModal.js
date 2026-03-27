const app = getApp();
const { request, post } = require('../../utils/request.js'); // 引入请求封装
const dataLoader = require('../../utils/dataLoader.js');

const defaultModalConfig = {
  upgrade: {
    title: '',
    desc: '',
    btnText: '',
    features: []
  }
};

Component({
  properties: {
    // 控制弹窗显示/隐藏
    showModal: {
      type: Boolean,
      value: false
    },
    modalConfig:{
      type:Object,
      value: null
    }
  },

  data: {
    mergedConfig: defaultModalConfig
  },

  lifetimes: {
    attached() {
      this.initModalConfig();
    }
  },

  observers: {
    // 监听showModal变化，重置表单
    'showModal': function(newVal) {
      if (!newVal) {
        this.resetForm();
      } else {
        this.initModalConfig(); // 弹窗显示时也尝试获取一次
      }
    },
    'modalConfig': function(newConfig) {
      if (newConfig && newConfig.upgrade) {
        this.setData({ mergedConfig: newConfig });
      }
    }
  },

  methods: {
    async initModalConfig() {
      if (this.data.modalConfig && this.data.modalConfig.upgrade && this.data.modalConfig.upgrade.title) {
        this.setData({ mergedConfig: this.data.modalConfig });
        return;
      }
      
      try {
        const config = await dataLoader.loadConfig('system');
        if (config && config.common && config.common.modals) {
          this.setData({ mergedConfig: config.common.modals });
        }
      } catch (e) {
        console.error("加载升级弹窗配置失败", e);
      }
    },

    performLogin(){
    
    },


    // 执行登录
    doLogin(code) {
      
    },

    // 关闭弹窗
    hideModal() {
      this.setData({ showModal: false });
      // 重置全局弹窗状态
      app.globalData.isUpgradeModalShow = false;
      // 触发弹窗关闭事件，并告知行为是取消
      this.triggerEvent('modalUpgradeClose', { action: 'cancel' });
    },

    // 重置表单
    resetForm() {
      this.setData({
     
      });
    },

    goToRecharge() {
      this.setData({ showModal: false });
      app.globalData.isUpgradeModalShow = false;
      
      // 触发确定事件，供页面根据此动作放行跳转逻辑而不被打断
      this.triggerEvent('modalUpgradeClose', { action: 'confirm' });
      
      wx.navigateTo({
        url: '/pages/recharge/recharge'
      });
    },
  },


  detached() {
   
  }
});