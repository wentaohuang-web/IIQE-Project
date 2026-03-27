const dataLoader = require('../../utils/dataLoader.js');
const app = getApp();
const {  post } = require('../../utils/request.js');
const api = require('../../utils/api.js');
Page({
  data: {
    pageData: {},
    activeTab: 0,
    uploadedImages:[],
    submitting: false,
    formValue: {
      description: '',
      contact: ''
    },
    selectionStart: -1,
    selectionEnd: -1
  },



  onLoad: async function (options) {
    const config = await dataLoader.loadConfig('feedback');
    if (config) {
      this.setData({
        pageData: config
      });
      
      const title = config.headerTitle || config.pageTitle;
      if (title) {
        wx.setNavigationBarTitle({
          title: title
        });
      }
    }
    this._initQuestionList();
  },

  onReady(){
    this._initQuestionList();
  },

  onTabTap: function (e) {
    const index = e.currentTarget.dataset.index;
    this.setData({
      activeTab: index
    });
    if(index == 2){
      this._initQuestionList();
    }
  },

  onToggleFaq: function (e) {
    const index = e.currentTarget.dataset.index;
    const key = `pageData.faqs[${index}].open`;
    this.setData({
      [key]: !this.data.pageData.faqs[index].open
    });
  },

  onDescriptionInput: function (e) {
    this.setData({
      'formValue.description': e.detail.value
    });
  },

  onContactInput: function (e) {
    this.setData({
      'formValue.contact': e.detail.value
    });
  },

  onUploadTap: function () {
    wx.showActionSheet({
      itemList: ['从相册选择', '拍照'],
      success: (res) => {
       // 根据用户选择的索引执行不同的操作
       if (res.tapIndex === 0) {
        // 从相册选择
        this.chooseImageFromAlbum();
      } else if (res.tapIndex === 1) {
        // 拍照
        this.takePhoto();
      }
      }
    });
  },

  // 预览图片
previewImage(e) {
  const currentUrl = e.currentTarget.dataset.url;
  wx.previewImage({
    current: currentUrl, // 当前显示图片的http链接
    urls: this.data.uploadedImages // 需要预览的图片http链接列表
  });
},

// 删除图片
deleteImage(e) {
  const index = e.currentTarget.dataset.index;
  const newImages = [...this.data.uploadedImages];
  newImages.splice(index, 1); // 删除对应索引的图片
  this.setData({
    uploadedImages: newImages
  });
},


  // 从相册选择图片
  chooseImageFromAlbum() {
    wx.chooseMedia({
      count: 1, // 单次只能上传1张
      mediaType: ['image'], // 只允许选择图片
      sourceType: ['album'], // 来源：相册
      success: (res) => {
        // 获取图片临时路径
        const tempFilePath = res.tempFiles[0].tempFilePath;
        this.uploadImage(tempFilePath);
      }
    });
  },

  // 拍照获取图片
  takePhoto() {
    wx.chooseMedia({
      count: 1,
      mediaType: ['image'],
      sourceType: ['camera'], // 来源：相机
      success: (res) => {
        const tempFilePath = res.tempFiles[0].tempFilePath;
        this.uploadImage(tempFilePath);
      }
    });
  },

  async uploadImage(tempFilePath) {
    console.log(tempFilePath);
    await wx.uploadFile({
      url:app.globalData.baseUrl + api.COMMON_UPLOAD,
      header:{
        'App-id':app.globalData.appId,
        'token':app.globalData.token || ""
      },
      filePath: tempFilePath,
      name: 'file',
      formData: { },
      // 上传成功
      success: (res) => {
        var obj = JSON.parse(res.data);
        if(obj.code == 200){
          this.setData({
            uploadedImages: [...this.data.uploadedImages, obj.url]
          });
           wx.hideLoading();
           wx.showToast({ title: '上传成功', icon: 'success' });
        }else{
           wx.hideLoading();
           wx.showToast({ title: '上传失败', icon: 'error' });
        }
      }
    })
  },

  onSubmitFeedback: function () {
    const { description } = this.data.formValue;
    
    if (!description.trim()) {
      wx.showToast({
        title: '请填写反馈内容',
        icon: 'none'
      });
      return;
    }

    this.setData({ submitting: true });
    const params = {
      question:description,
      remark:this.data.formValue.contact,
      images:this.data.uploadedImages.length > 0 ? this.data.uploadedImages.join(",") : ""
    }

    post(api.QUESTION_CREATE, params).then(res => {
      this.setData({
        submitting: false,
        uploadedImages:[],
        'formValue.description': '',
        'formValue.contact': '',
        activeTab: 2 // 跳转到反馈记录
      });
      wx.showToast({
        title: '提交成功！',
        icon: 'success'
      });
    })
  },

  _initQuestionList(){
    this.setData({'pageData.records':[]});
    wx.showLoading({
      title: '加载中',
    })
    post(api.QUESTION_LIST,{}).then(res => {
      var arr = [];
        if(res){
          res.forEach(item => {
            arr.push({
              "date":item.createTime,
              "content":item.quertion,
              "status": item.status === '0' ? '处理中' : '已回复',
              "statusClass": item.status === '0' ? 'status-wait' : 'status-done',
              'adminReply':item.answter
            })
          });
          console.l
          this.setData({'pageData.records':arr});
        }
        wx.hideLoading();
    }).catch(err => {
      wx.hideLoading();
    })
  },

  onShareAppMessage: function () {
    return {
      title: this.data.pageData.pageTitle || '帮助与反馈',
      path: '/pages/feedback/feedback'
    };
  },

  onTextareaFocus: function() {
    const text = this.data.formValue.description || '';
    if (text.length > 0) {
      this.setData({
        selectionStart: 0,
        selectionEnd: text.length
      });
    }
  },

  onTextareaBlur: function() {
    this.setData({
      selectionStart: -1,
      selectionEnd: -1
    });
  }
});