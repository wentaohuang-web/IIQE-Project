/**
 * 题目处理通用工具类
 */

/**
 * 格式化题干文本（处理罗马数字换行等）
 * @param {String} text 原始文本
 * @returns {String} 格式化后的文本
 */
function formatText(text) {
  if (!text) return '';
  
  // 1. 先把所有的换行合并成空格，清理掉原始数据中不规范的分行
  let formatted = text.replace(/\n+/g, ' ');
  
  // 2. 识别罗马数字项目标识 i ii iii iv v 等 (有没有点均支持)
  const romanRegex = /(^|[^a-zA-Z])(viii|vii|vi|iii|ii|iv|ix|v|i|x)(\.?)(?![a-zA-Z])/gi;
  
  // 3. 执行替换：在识别到的罗马数字标识前加入换行符
  formatted = formatted.replace(romanRegex, (match, p1, p2, p3) => {
    return p1 + '\n' + p2 + p3;
  });
  
  return formatted.trim();
}

/**
 * 智能乱序策略
 * @param {Object} question 题目对象，必须包含 options(数组) 和 answer(字符串)
 * @param {Boolean} isExam 是否为模考模式（模考模式不乱序，只格式化）
 * @returns {Object} 包含 displayOptions 和 displayAnswer 的对象
 */
function processOptions(question, isExam = false) {
  const prefixes = ['A', 'B', 'C', 'D', 'E', 'F'];
  
  // 1. 构建带有原始标识的选项对象数组
  let rawOptions = question.options.map((text, index) => {
    return {
      text: text, // 不格式化选项，避免罗马数字换行
      originalPrefix: prefixes[index], // 记住它是原始的 A, B 还是 C
    };
  });

  // 2. 智能乱序策略
  let finalOptions = [];
  
  // 检查是否有引用其他选项的文案 (如 "A 和 B", "A 及 C", "A, B", "A + B")
  const hasReference = rawOptions.some(opt => /[A-F][\s\u3000]*[和及与,、+]|[A-F]\s+and\s+[A-F]/i.test(opt.text));

  if (hasReference || isExam) {
    // 有引用关系，或者在模考模式下，保持原样，不乱序
    finalOptions = rawOptions;
  } else {
    // 没有引用关系，进行乱序处理
    // 识别需要固定在底部的选项
    const keywordRegex = /以上[^\u4e00-\u9fa5]*(皆|全|都|各|均|所有|陈述|陳述|选项|選項)|符合.*?以上|以上皆/i;
    
    const fixedOptions = [];
    const shuffleOptions = [];

    rawOptions.forEach(opt => {
      if (keywordRegex.test(opt.text)) {
        fixedOptions.push(opt);
      } else {
        shuffleOptions.push(opt);
      }
    });

    // 打乱普通选项
    shuffleOptions.sort(() => 0.5 - Math.random());

    // 合并：乱序部分 + 固定部分
    finalOptions = [...shuffleOptions, ...fixedOptions];
  }
  
  // 3. 重新赋予当前的 A, B, C, D 前缀
  let displayAnswer = '';
  const displayOptions = finalOptions.map((opt, index) => {
    const currentPrefix = prefixes[index];
    if (opt.originalPrefix === question.answer) {
      displayAnswer = currentPrefix;
    }
    return {
      prefix: currentPrefix, // 这是显示的 Prefix (界面上的 A, B...)
      originalPrefix: opt.originalPrefix, // 这是逻辑的 Prefix (用于核对答案)
      text: opt.text
    };
  });

  return {
    displayOptions,
    displayAnswer
  };
}

module.exports = {
  formatText,
  processOptions
};