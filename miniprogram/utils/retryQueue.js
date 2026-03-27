const GLOBAL_RETRY_URLS = ['/api/study/submit', '/api/study/submitBatch', '/api/exam/submit'];
const GLOBAL_RETRY_LIMIT = 100;

function shouldEnqueueGlobalRetry(requestOptions) {
  if (!requestOptions || requestOptions.method !== 'POST' || !requestOptions.url) {
    return false;
  }
  return GLOBAL_RETRY_URLS.some((url) => requestOptions.url.includes(url));
}

function buildRetryQueueItem(requestOptions, timestamp = Date.now()) {
  return {
    url: requestOptions.url,
    method: requestOptions.method,
    data: requestOptions.data,
    timestamp
  };
}

function enqueueRetryItem(existingQueue, item, maxLength = GLOBAL_RETRY_LIMIT) {
  const nextQueue = Array.isArray(existingQueue) ? [...existingQueue] : [];
  nextQueue.push(item);
  if (nextQueue.length > maxLength) {
    nextQueue.splice(0, nextQueue.length - maxLength);
  }
  return nextQueue;
}

function getStudyRetryCacheKey(userInfo) {
  const uid = userInfo && userInfo.id ? userInfo.id : 'guest';
  return `study_retry_queue_${uid}`;
}

async function replayGlobalRetryQueue(queue, requestFn) {
  const remaining = [];
  for (const item of queue || []) {
    try {
      await requestFn({
        url: item.url,
        method: item.method,
        data: item.data,
        showLoading: false,
        _isRetry: true
      });
    } catch (error) {
      remaining.push(item);
    }
  }
  return remaining;
}

module.exports = {
  GLOBAL_RETRY_LIMIT,
  GLOBAL_RETRY_URLS,
  buildRetryQueueItem,
  enqueueRetryItem,
  getStudyRetryCacheKey,
  replayGlobalRetryQueue,
  shouldEnqueueGlobalRetry
};