const { get, post } = require("./request.js");
const api = require("./api.js");
// =========================================================================
// 1. 常量与配置
// =========================================================================

// 旧版数据加载器的静态资源基础域名
// P0-3: 根据全局生产环境开关动态切换，避免真机运行时访问 localhost 导致加载失败
const _app = getApp();
const STATIC_BASE_URL = (_app && _app.globalData && _app.globalData.isProduction)
  ? 'https://yuyukid.com/iiqe/config/'
  : 'https://yuyukid.com/iiqe/config/';
// =========================================================================
// 2. 私有辅助方法 
// =========================================================================

/**
 * 递归修复旧版数据中的图片相对路径
 */
const _fixImagePaths = (obj) => {
  if (!obj || typeof obj !== "object") return obj;

  for (let key in obj) {
    if (typeof obj[key] === "string" && (key.toLowerCase().includes("path") || key.toLowerCase().includes("url") || key.toLowerCase().includes("icon") || key.toLowerCase().includes("avatar"))) {
      if (obj[key].startsWith("images/")) {
        obj[key] = "/" + obj[key];
      } else if (obj[key].startsWith("../../images/")) {
        obj[key] = obj[key].replace("../../images/", "/images/");
      }
    } else if (typeof obj[key] === "object") {
      _fixImagePaths(obj[key]);
    }
  }
  return obj;
};

/**
 * 加载远程静态 JSON 数据内容
 */
const _fetchStaticJson = (filename) => {
  return new Promise((resolve, reject) => {
    wx.request({
      url: `${STATIC_BASE_URL}${filename}`,
      method: 'GET',
      header: {
        'content-type': 'application/json'
      },
      success: (res) => {
        const parsedData = res.data;
        if (parsedData) {
          resolve(parsedData);
        } else {
          reject(new Error(`JS内容解析为空或失败: ${filename}`));
        }
      },
      fail: (err) => {
        reject(new Error(`网络请求失败: ${err.errMsg}`));
      }
    });
  });
};

/**
 * 旧版兼容调度器 (处理 config / data / rate 等类型结构)
 */
const _legacyLoader = async (type, code) => {
  if (!code) return null;
  const safeCode = code.toLowerCase();
  
  if (dataLoader._cache[type] && dataLoader._cache[type][safeCode]) {
    return dataLoader._cache[type][safeCode];
  }

  try {
    let filename = '';
    switch (type) {
      case 'config':
        filename = `config_${safeCode}.json`; 
        break;
      case 'rate':
        filename = `rate_${safeCode}.json`; 
        break;
      case 'data':
        filename = `data_${safeCode}.json`;
        break;
      default:
        throw new Error(`不支持的数据类型：${type}`);
    }
    
    const rawData = await _fetchStaticJson(filename);
    const cloned = JSON.parse(JSON.stringify(rawData));
    const processed = _fixImagePaths(cloned);
    
    if (!dataLoader._cache[type]) {
      dataLoader._cache[type] = {};
    }
    dataLoader._cache[type][safeCode] = processed;
    
    return processed;
  } catch (e) {
    console.error(`[DataLoader] 旧版请求加载失败 (${type}:${code}):`, e.message);
    return null;
  }
};

// =========================================================================
// 3. 核心暴露实例 (Data Loader)
// =========================================================================

/**
 * 核心数据加载器 (遵循白皮书设计的 3 级结构)
 * 用于从后端加载科目详情、章节列表以及题目缓存，并向下兼容原有的静态 JSON 解析加载。
 */
const dataLoader = {
  // -------------------------
  // 缓存池
  // -------------------------
  _cache: {
    // ---- 新版白皮书结构缓存 ----
    subjects: {},   // 科目静态信息 (课程大纲、题目总数、版本号等)
    chapters: {},   // 章节目录
    questions: {},  // 题目原文详情 (Key: questionId)
    
    // ---- 兼容全局旧版配置缓存 ----
    config: {},     // 配置数据缓存
    rate: {},       // 费率数据缓存
    data: {}        // 表格类基础业务数据缓存
  },

  // -------------------------
  // 新版设计方法
  // -------------------------

  /**
   * 获取科目考纲及统计信息 (对应白皮书 Subject 表)
   * 接口: /common/subject/info?code=p1
   */
  async getSubjectDetail(subjectCode) {
    if (!subjectCode) return null;
    const safeCode = subjectCode.toLowerCase();
    
    // 优先返回缓存
    if (this._cache.subjects[safeCode]) return this._cache.subjects[safeCode];
    
    try {
      const data = await get(api.EXAM_COMMON_SUBJECT, { code: safeCode });
      this._cache.subjects[safeCode] = data;
      return data;
    } catch (e) {
      console.error("[DataLoader] 获取科目详情失败:", safeCode, e);
      return null;
    }
  },

  /**
   * 获取科目的章节列表 (对应白皮书 Chapter 表)
   * 接口: /common/subject/chapters?subjectId=1
   */
  async getChapters(subjectId) {
    if (!subjectId) return [];
    if (this._cache.chapters[subjectId]) return this._cache.chapters[subjectId];

    try {
      const data = await get(api.EXAM_COMMON_CHAPTERS, { subjectId });
      this._cache.chapters[subjectId] = data;
      return data;
    } catch (e) {
      console.error("[DataLoader] 获取章节列表失败:", subjectId, e);
      return [];
    }
  },

  /**
   * 批量预加载题目详情 (遵循白皮书设计的 Backpressure 策略)
   * 将题目原文存入内存缓存，以供同步渲染。
   * 接口: /common/question/batch (POST 方式)
   */
  async preloadQuestions(questionIds) {
    if (!questionIds || questionIds.length === 0) return;

    // 过滤掉已经在缓存中的 ID
    const missingIds = questionIds.filter(id => !this._cache.questions[id]);
    if (missingIds.length === 0) return;

    // 每次最多加载 50 条，防止请求过载
    const batchSize = 50;
    for (let i = 0; i < missingIds.length; i += batchSize) {
      const batch = missingIds.slice(i, i + batchSize);
      try {
        const results = await post(api.EXAM_COMMON_QUESTION, { ids: batch });
        if (Array.isArray(results)) {
          results.forEach(q => {
            if (q && q.id) {
              this._cache.questions[q.id] = q;
            }
          });
        }
      } catch (e) {
        console.error("[DataLoader] 批量预加载题目失败:", batch, e);
      }
    }
  },

  /**
   * 同步获取单条题目详情 (前提是已通过 preloadQuestions 加载)
   */
  getQuestionFromCache(id) {
    return this._cache.questions[id] || null;
  },

  /**
   * 清除特定科目或全部缓存 (用于版本更新垃圾回收)
   */
  clearCache(subjectCode = null) {
    if (subjectCode) {
      delete this._cache.subjects[subjectCode.toLowerCase()];
    } else {
      this._cache = { subjects: {}, chapters: {}, questions: {}, config: {}, rate: {}, data: {} };
    }
  },

  // -------------------------
  // 混合兼容及业务特定方法
  // -------------------------

  /**
   * 获取考期数据
   * 恢复使用旧版数据加载器从远程/本地接口获取 data_examtime.json
   */
  async getExamDates(subjectCode) {
    if (!subjectCode) return null;
    const safeCode = subjectCode.toLowerCase();
    
    try {
      // 使用旧版 loader 加载 data_examtime.json
      const examDataMap = await _legacyLoader("data", "examtime");
      
      if (examDataMap && examDataMap[safeCode]) {
        return examDataMap[safeCode];
      } else {
        console.warn(`[DataLoader] 未找到科目 ${safeCode} 的考期数据`);
        return null;
      }
    } catch(e) {
      console.error("[DataLoader] 加载考期数据失败:", e);
      return null;
    }
  },

  // ================= 兼容外部旧版方法的导出 =================
  loadConfig: async (code) => _legacyLoader("config", code),
  loadRate: async (code) => _legacyLoader("rate", code),
  loadData: async (code) => _legacyLoader("data", code),
  
  loadConfigSync: async (code) => _legacyLoader("config", code),
  loadRateSync: async (code) => _legacyLoader("rate", code),
  loadDataSync: async (code) => _legacyLoader("data", code)
};

module.exports = dataLoader;