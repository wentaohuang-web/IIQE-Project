function generateActivityPlaceholder(totalDone) {
  const days = [];
  const baseDate = new Date();
  baseDate.setDate(baseDate.getDate() - 29);
  for (let index = 0; index < 30; index += 1) {
    const currentDate = new Date(baseDate);
    currentDate.setDate(currentDate.getDate() + index);
    const dateStr = `${currentDate.getMonth() + 1}/${currentDate.getDate()}`;
    const avgDaily = Math.max(0, Math.round(totalDone / 30));
    const total = avgDaily === 0 ? 0 : avgDaily + (index % 5);
    const newCount = Math.floor(total * 0.4);
    days.push({ date: dateStr, newCount, reviewCount: total - newCount });
  }
  return days;
}

function getMockReportData() {
  return {
    score: 72,
    poolStatus: [
      { value: 650, name: '🟢 已掌握' },
      { value: 120, name: '🟡 复习中' },
      { value: 30, name: '🔴 错题回炉' },
      { value: 200, name: '⚪ 未触及' }
    ],
    chapterStats: [
      { name: 'Ch1', masterRate: 86, weight: 10 },
      { name: 'Ch2', masterRate: 90, weight: 15 },
      { name: 'Ch3', masterRate: 48, weight: 30 },
      { name: 'Ch4', masterRate: 84, weight: 25 },
      { name: 'Ch5', masterRate: 68, weight: 10 },
      { name: 'Ch6', masterRate: 53, weight: 10 }
    ],
    examHistory: [
      { date: '2/20', score: 44 },
      { date: '2/24', score: 61 },
      { date: '2/26', score: 68 },
      { date: '2/27', score: 79 }
    ],
    activity: generateActivityPlaceholder(180),
    weaknessStats: {
      stubbornCount: 12,
      recentCount: 45,
      avgTime: '18.5s',
      timeDesc: '做题速度正常，没有明显的瞎猜情况。',
      dueReview: 154
    }
  };
}

function getEmptyReportData() {
  return {
    score: 0,
    poolStatus: [
      { value: 0, name: '🟢 已掌握' },
      { value: 0, name: '🟡 复习中' },
      { value: 0, name: '🔴 错题回炉' },
      { value: 1000, name: '⚪ 未触及' }
    ],
    chapterStats: [],
    examHistory: [],
    activity: generateActivityPlaceholder(0),
    weaknessStats: {
      stubbornCount: 0,
      recentCount: 0,
      avgTime: '-',
      timeDesc: '暂无可展示的诊断数据',
      dueReview: 0
    }
  };
}

function isEmptyReportData(data) {
  if (!data) return true;
  const hasChapterStats = Array.isArray(data.chapterStats) && data.chapterStats.length > 0;
  const hasExamHistory = Array.isArray(data.examHistory) && data.examHistory.length > 0;
  const dueReview = data.weaknessStats && data.weaknessStats.dueReview ? data.weaknessStats.dueReview : 0;
  return !hasChapterStats && !hasExamHistory && dueReview === 0 && Number(data.score || 0) === 0;
}

function adaptBackendData(raw) {
  if (!raw) return getEmptyReportData();

  const score = raw.overview && raw.overview.predictedScore ? raw.overview.predictedScore : 0;

  const pool = raw.poolStatus || {};
  const totalScope = 1000;
  const masteredCount = pool.masteredCount || 0;
  const learningCount = pool.learningCount || 0;
  const doneCount = pool.doneCount || 0;
  const errorCount = Math.max(0, doneCount - masteredCount - learningCount);
  const untouched = Math.max(0, totalScope - doneCount);
  const poolStatus = [
    { value: masteredCount, name: '🟢 已掌握' },
    { value: learningCount, name: '🟡 复习中' },
    { value: errorCount > 0 ? errorCount : 0, name: '🔴 错题回炉' },
    { value: untouched, name: '⚪ 未触及' }
  ];

  const chapterStats = (raw.chapterStats || []).map((chapter) => ({
    name: chapter.chapterName || `Ch${chapter.chapterId || '?'}`,
    masterRate: chapter.correctRate || 0,
    weight: chapter.weight || 0
  }));

  const examHistory = (raw.examHistory || []).map((exam) => {
    let date = '';
    if (exam.createTime) {
      const parsed = new Date(exam.createTime);
      if (!Number.isNaN(parsed.getTime())) {
        date = `${parsed.getMonth() + 1}/${parsed.getDate()}`;
      }
    }
    return { date, score: exam.score || 0 };
  });

  const weakPoints = raw.weakPoints || [];
  const weaknessStats = {
    stubbornCount: weakPoints.length,
    recentCount: doneCount,
    avgTime: '-',
    timeDesc: weakPoints.length > 0 ? `有 ${weakPoints.length} 个薄弱章节需要重点突击` : '暂无明显薄弱章节',
    dueReview: learningCount
  };

  return {
    score,
    poolStatus,
    chapterStats,
    examHistory,
    activity: raw.activity && raw.activity.length > 0
      ? raw.activity.map((item) => ({ date: item.date || '', newCount: item.newCount || 0, reviewCount: item.reviewCount || 0 }))
      : generateActivityPlaceholder(doneCount),
    weaknessStats
  };
}

module.exports = {
  adaptBackendData,
  generateActivityPlaceholder,
  getEmptyReportData,
  getMockReportData,
  isEmptyReportData
};