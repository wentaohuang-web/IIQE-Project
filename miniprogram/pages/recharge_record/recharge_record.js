const dataLoader = require('../../utils/dataLoader.js');
const { request, get, post } = require('../../utils/request.js');
const api = require('../../utils/api.js');
Page({
  data: {
    pageData: {},
    originList: [],      
    total: 0,            
    queryParams: {      
      pageNum: 1,
      pageSize: 10
    },

    loading: false,     
    hasMore: true,       
    noData: false,       
    isRefreshing: false 
  },

  onLoad: async function (options) {
    try {

      const config = await dataLoader.loadConfig('recharge_record');
      if (config) {
        this.setData({
          pageData: config
        });
        // 设置导航栏标题
        if (config.headerTitle) {
          wx.setNavigationBarTitle({
            title: config.headerTitle
          });
        }
      }

      this.initTotal();
      await this.loadRechargeRecord();
    } catch (err) {
      console.error('充值记录页面初始化失败：', err);
      this.setData({
        loading: false,
        noData: true,
        hasMore: false
      });
      wx.showToast({
        title: '加载失败，请重试',
        icon: 'none'
      });
    }
  },

  initTotal(){
     post(api.PAY_RECHARGE_SUM_URL,{}).then(res => {
      this.setData({'pageData.summary.amount':res.total});
    })
  },

  
  async loadRechargeRecord(isRefresh = false) {

    if (this.data.loading) return;


    if (isRefresh) {
      this.setData({
        isRefreshing: true,
        loading: true
      });

      this.data.queryParams.pageNum = 1;
    } else {
      this.setData({ loading: true });
    }

    try {

      const res = await post(api.PAY_RECHARGE_LOG_URL, this.data.queryParams, {
        showLoading: false 
      });
      
      var { rows = [], total = 0, code } = res;
      rows = this.buildData(rows);
      if (code !== 200) {
        throw new Error('充值记录接口返回异常');
      }


      let newList = isRefresh ? rows : [...this.data.originList, ...rows];


      this.setData({
        originList: newList,
        total: total,
        loading: false,
        isRefreshing: false,

        hasMore: newList.length < total,

        noData: newList.length === 0
      });

    } catch (err) {
      console.error('加载充值记录失败：', err);

      this.setData({
        loading: false,
        isRefreshing: false,

        noData: this.data.queryParams.pageNum === 1,
        hasMore: false
      });

      if (!isRefresh) {
        wx.showToast({
          title: err.message || '加载失败',
          icon: 'none'
        });
      }
    }
  },

  buildData: function(list){
    var arr = [];
    for(var i = 0; i < list.length; i++){
      var obj = {
        'title':'高级会员 - '+list[i].goodsName,
        'date':list[i].createTime,
        'amount':list[i].payResult === '10' ? '-'+list[i].payMoney : list[i].payMoney,
        'statusText':list[i].payResult === '10' ? '充值成功' : '充值失败',
        'statusClass':list[i].payResult === '10' ? 'status-success' : 'status-fail',
        'iconStyle':list[i].payResult === '10' ? 'background: #fff7e6; color: #ff9f1a;' : '"background: #f0f0f0; color: #999;"'
      };
      

      arr.push(obj);
    }
    return arr;
  },

  
  onReachBottom() {

    if (!this.data.hasMore || this.data.loading) return;


    this.setData({
      'queryParams.pageNum': this.data.queryParams.pageNum + 1
    }, () => {

      this.loadRechargeRecord();
    });
  },

  
  onPullDownRefresh() {

    this.loadRechargeRecord(true).finally(() => {

      wx.stopPullDownRefresh();
    });
  },

  onShareAppMessage: function () {
    return {
      title: this.data.pageData.pageTitle || '充值记录',
      path: '/pages/recharge_record/recharge_record'
    };
  },

  reloadData() {
    this.setData({
      queryParams: {
        pageNum: 1,
        pageSize: 10
      },
      hasMore: true
    });
    this.loadRechargeRecord();
  }
});