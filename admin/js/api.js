window.iiqeApi = (() => {
    const token = () => localStorage.getItem('token') || sessionStorage.getItem('token') || '';
    const toQuery = (params = {}) => {
        const usp = new URLSearchParams();
        Object.keys(params).forEach((k) => {
            const v = params[k];
            if (v !== undefined && v !== null && v !== '') usp.append(k, v);
        });
        const s = usp.toString();
        return s ? `?${s}` : '';
    };
    const request = async (url, options = {}) => {
        const headers = options.headers || {};
        if (!(options.body instanceof FormData) && !headers['Content-Type']) headers['Content-Type'] = 'application/json';
        const t = token();
        if (t) headers['Authorization'] = `Bearer ${t}`;
        const res = await fetch(url, { credentials: 'include', ...options, headers });
        const text = await res.text();
        let data = {};
        try { data = text ? JSON.parse(text) : {}; } catch (e) { data = { code: res.ok ? 200 : 500, msg: text }; }
        if (!res.ok || Number(data.code) !== 200) throw new Error(data.msg || `请求失败(${res.status})`);
        return data.data !== undefined ? data.data : data;
    };
    return {
        get: (url, params) => request(`${url}${toQuery(params)}`),
        post: (url, body, form = false) => request(url, { method: 'POST', body: form ? body : JSON.stringify(body || {}) }),
        put: (url, body) => request(url, { method: 'PUT', body: JSON.stringify(body || {}) }),
        del: (url) => request(url, { method: 'DELETE' }),
        download: (url, params) => window.open(`${url}${toQuery(params)}`, '_blank')
    };
})();
