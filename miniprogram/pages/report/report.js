const echarts = require('../../ec-canvas/echarts');
const { get } = require('../../utils/request.js');
const api = require('../../utils/api.js');
const {
  adaptBackendData,
  generateActivityPlaceholder,
  getEmptyReportData,
  getMockReportData,
  isEmptyReportData
} = require('./report.logic.js');

// 常量定义
// P0-2: 统一从全局读取生产环境开关
// const IS_PRODUCTION 已迁移至 app.globalData.isProduction
const app = getApp();
const REPORT_API = api.EXAM_REPORT_DIAGNOSTIC;

function getGaugeOption(score) {
  return {
    series: [{
      type: 'gauge',
      startAngle: 180,
      endAngle: 0,
      min: 0,
      max: 100,
      splitNumber: 10,
      axisLine: {
        lineStyle: {
          width: 12,
          color: [[0.69, '#FF6E76'], [0.85, '#FDDD60'], [1, '#7CFFB2']]
        }
      },
      pointer: { length: '60%', width: 5 },
      axisTick: { show: false },
      splitLine: { show: false },
      axisLabel: { show: false },
      detail: {
        fontSize: 26,
        offsetCenter: [0, '20%'],
        formatter: '{value} 分'
      },
      data: [{ value: score }] 
    }]
  };
}

function getPieOption(poolData) {
  return {
    tooltip: { trigger: 'item', formatter: '{b}: {c}题 ({d}%)', confine: true },
    legend: {
      orient: 'horizontal',
      bottom: 0,
      itemWidth: 10,
      itemHeight: 10,
      textStyle: { fontSize: 12 }
    },
    color: ['#67c23a', '#e6a23c', '#f56c6c', '#dcdfe6'],
    series: [{
      type: 'pie',
      radius: ['45%', '75%'],
      center: ['50%', '42%'],
      avoidLabelOverlap: false,
      label: { show: false },
      labelLine: { show: false },
      data: poolData || [
        { value: 0, name: '🟢 已掌握' },
        { value: 0, name: '🟡 复习中' },
        { value: 0, name: '🔴 错题回炉' },
        { value: 0, name: '⚪ 未触及' }
      ]
    }]
  };
}

function getChapterOption(chapterData) {
  const categories = chapterData ? chapterData.map(item => item.name) : [];
  const masterRates = chapterData ? chapterData.map(item => item.masterRate) : [];
  const weights = chapterData ? chapterData.map(item => item.weight) : [];

  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, confine: true },
    legend: { top: 0, textStyle: { fontSize: 11 } },
    grid: { top: 30, left: 35, right: 10, bottom: 20 },
    xAxis: { type: 'category', data: categories, axisLabel: { interval: 0, fontSize: 10 } },
    yAxis: { type: 'value', max: 100, axisLabel: { formatter: '{value}%' } },
    series: [
      { name: '掌握率', type: 'bar', data: masterRates, itemStyle: { color: '#409eff', borderRadius: [2, 2, 0, 0] } },
      { name: '权重', type: 'line', data: weights, itemStyle: { color: '#f56c6c' }, symbol: 'circle', symbolSize: 6, lineStyle: { type: 'dashed' } }
    ]
  };
}

function getExamOption(examData) {
  const dates = examData ? examData.map(item => item.date) : [];
  const scores = examData ? examData.map(item => item.score) : [];

  return {
    tooltip: { trigger: 'axis', confine: true },
    grid: { top: 15, left: 30, right: 20, bottom: 25 },
    xAxis: { type: 'category', data: dates },
    yAxis: { type: 'value', min: 0, max: 100 },
    series: [{
      data: scores, type: 'line', smooth: true,
      areaStyle: {
        color: {
          type: 'linear', x: 0, y: 0, x2: 0, y2: 1,
          colorStops: [{ offset: 0, color: 'rgba(142,68,173,0.5)' }, { offset: 1, color: 'rgba(142,68,173,0.1)' }]
        }
      },
      itemStyle: { color: '#8e44ad' },
      label: { show: true, position: 'top', fontSize: 11, color: '#606266' }
    }]
  };
}

function getActivityOption(activityData) {
  const days = activityData ? activityData.map(item => item.date) : [];
  const newData = activityData ? activityData.map(item => item.newCount) : [];
  const reviewData = activityData ? activityData.map(item => item.reviewCount) : [];

  return {
    tooltip: { trigger: 'axis', axisPointer: { type: 'shadow' }, confine: true },
    legend: { data: ['新题', '复习'], top: 0, textStyle: { fontSize: 11 } },
    dataZoom: [
      { type: 'slider', show: true, xAxisIndex: [0], start: 50, end: 100, height: 16, bottom: 5, borderColor: 'transparent', backgroundColor: '#f4f4f5', fillerColor: 'rgba(32,178,170,0.2)' },
      { type: 'inside', xAxisIndex: [0], start: 50, end: 100 }
    ],
    grid: { top: 30, left: 40, right: 10, bottom: 45 },
    xAxis: { type: 'category', data: days, axisLabel: { fontSize: 10 } },
    yAxis: { type: 'value' },
    series: [
      {
        name: '新题', type: 'bar', stack: '总量', data: newData,
        itemStyle: { color: '#00Bfff' } 
      },
      {
        name: '复习', type: 'bar', stack: '总量', data: reviewData,
        itemStyle: { color: '#FF8C00', borderRadius: [2, 2, 0, 0] } 
      }
    ]
  };
}


Page({
  data: {
    currentSubject: '', // C21: 不再硬编码，在 onLoad 中从 URL 参数或全局状态获取
    targetUserId: null,
    isTutorMode: false,
    showEmptyState: false,
    reportStatusText: '',
    ecGauge: { lazyLoad: true },
    ecPie: { lazyLoad: true },
    ecChapter: { lazyLoad: true },
    ecExam: { lazyLoad: true },
    ecActivity: { lazyLoad: true },
    reportData: null // 增加数据存储
  },

  onLoad(options) {
    // C-P1-7 修复: wxml 中 tab data-sub 为 '1'/'3', 须确保 currentSubject 使用数字ID
    // 映射 subjectCode → tab ID: p1→1, p3→3; 也接受直接传入的 '1'/'3'
    const subjectCodeMap = { 'p1': '1', 'p3': '3', '1': '1', '3': '3' };
    const rawCode = options.subjectCode || options.subject || app.globalData.currentSubjectCode || 'p1';
    const subjectId = subjectCodeMap[rawCode] || '1';
    this.setData({ currentSubject: subjectId });

    // 如果带了 userId 或 targetUserId 参数，说明是推广中心(助教)通过链接查看徒弟的报告
    const uid = options.userId || options.targetUserId;
    if (uid || options.readonly === 'true') {
      this.setData({ 
        targetUserId: uid || null,
        isTutorMode: true
      });
      wx.setNavigationBarTitle({ title: '学习诊断报告 (辅导视图)' });
    }
  },

  onReady() {
    this.fetchReportData();
  },

  fetchReportData() {
    if (this._isFetching) return;
    this._isFetching = true;

    wx.showLoading({ title: '正在分析...', mask: true });

    const url = this.data.isTutorMode
      ? `${REPORT_API}?userId=${this.data.targetUserId}&subjectCode=${this.data.currentSubject}`
      : `${REPORT_API}?subjectCode=${this.data.currentSubject}`;

    get(url).then(res => {
      this._isFetching = false;
      const adapted = adaptBackendData(res);
      this.setData({
        reportData: adapted,
        showEmptyState: isEmptyReportData(adapted),
        reportStatusText: isEmptyReportData(adapted) ? '当前科目暂无可展示的诊断数据' : ''
      }, () => {
        this.refreshCharts();
        wx.hideLoading();
      });
    }).catch(() => {
      this._isFetching = false;
      wx.hideLoading();

      if (this.shouldUseMockReportData()) {
        const mockData = getMockReportData();
        this.setData({
          reportData: mockData,
          showEmptyState: false,
          reportStatusText: '当前展示的是演示数据'
        }, () => {
          this.refreshCharts();
        });
        wx.showToast({ title: '已切换演示数据', icon: 'none' });
        return;
      }

      const emptyData = getEmptyReportData();
      this.setData({
        reportData: emptyData,
        showEmptyState: true,
        reportStatusText: '获取失败，当前展示空状态图表'
      }, () => {
        this.refreshCharts();
      });
      wx.showToast({ title: '获取数据失败', icon: 'none' });
    });
  },

  shouldUseMockReportData() {
    return app.globalData.enableMockReportData === true;
  },

  initEchart(chartId, option, cacheKey) {
    if (this[cacheKey]) {
      this[cacheKey].setOption(option);
    } else {
      this.selectComponent(chartId).init((canvas, width, height, dpr) => {
        const chart = echarts.init(canvas, null, { width, height, devicePixelRatio: dpr });
        chart.setOption(option);
        this[cacheKey] = chart;
        return chart;
      });
    }
  },

  /**
   * 将后端返回的原始数据结构适配为前端 ECharts 渲染所需的格式
   * 后端结构: { overview, chapterStats, weakPoints, examHistory, poolStatus }
   * 前端需要: { score, poolStatus(数组), chapterStats(含masterRate/weight), examHistory(含date/score), activity, weaknessStats }
   */

  refreshCharts() {
    const data = this.data.reportData;
    if (!data) return;

    this.initEchart('#chart-gauge', getGaugeOption(data.score), '_gaugeChart');
    this.initEchart('#chart-pie', getPieOption(data.poolStatus), '_pieChart');
    this.initEchart('#chart-bar-chapter', getChapterOption(data.chapterStats), '_chapterChart');
    this.initEchart('#chart-line-exam', getExamOption(data.examHistory), '_examChart');
    this.initEchart('#chart-bar-activity', getActivityOption(data.activity), '_activityChart');
  },

  viewWeakness() {
    let url = '/pages/mistakes/mistakes?type=weakness';
    
    // 如果是助教模式，追加只读标识和目标用户ID，防止污染徒弟的刷题算法数据
    if (this.data.isTutorMode) {
      url += `&targetUserId=${this.data.targetUserId}&readonly=true`;
      wx.showToast({
        title: '已开启只读辅导模式',
        icon: 'none',
        duration: 2000
      });
    }

    wx.navigateTo({
      url: url
    });
  },

  switchSubject(e) {
    const sub = e.currentTarget.dataset.sub;
    if (this.data.currentSubject === sub) return;
    if (this._isFetching) return; // 切换时防止请求并发
    this.setData({ currentSubject: sub });
    
    this.fetchReportData();
  }
});
