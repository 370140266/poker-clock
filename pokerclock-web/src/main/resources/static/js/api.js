/* API 封装：统一令牌、错误与 401 处理 */
(function () {
  var TOKEN_KEY = 'pokerclock_admin_token';

  window.PokerAuth = {
    token: function () {
      return sessionStorage.getItem(TOKEN_KEY) || '';
    },
    isLoggedIn: function () {
      return !!this.token();
    },
    setToken: function (token) {
      if (token) {
        sessionStorage.setItem(TOKEN_KEY, token);
      } else {
        sessionStorage.removeItem(TOKEN_KEY);
      }
    },
    clear: function () {
      sessionStorage.removeItem(TOKEN_KEY);
    }
  };

  var http = axios.create({ timeout: 30000 });

  http.interceptors.request.use(function (config) {
    var token = PokerAuth.token();
    if (token) {
      config.headers['X-Admin-Token'] = token;
    }
    return config;
  });

  function normalizeError(error) {
    var response = error.response;
    var message = '网络请求失败，请检查服务是否运行';
    if (response) {
      if (response.data && response.data.message) {
        message = response.data.message;
      } else if (response.status === 401) {
        message = '登录已过期，请重新登录';
      } else if (response.status === 404) {
        message = '请求的资源不存在';
      } else if (response.status >= 500) {
        message = '服务器内部错误';
      } else {
        message = '请求失败（HTTP ' + response.status + '）';
      }
    } else if (error.code === 'ECONNABORTED') {
      message = '请求超时，请稍后重试';
    }
    var normalized = new Error(message);
    normalized.status = response ? response.status : 0;
    return normalized;
  }

  http.interceptors.response.use(function (response) {
    if (response.config.responseType === 'blob') {
      return response;
    }
    var body = response.data;
    if (!body || body.code !== 0) {
      var error = new Error(body && body.message ? body.message : '请求失败');
      error.code = body ? body.code : -1;
      throw error;
    }
    return body.data;
  }, function (error) {
    var normalized = normalizeError(error);
    var url = error.config && error.config.url ? error.config.url : '';
    if (normalized.status === 401 && url.indexOf('/api/auth/login') < 0) {
      PokerAuth.clear();
      EventBus.$emit('unauthorized');
    }
    return Promise.reject(normalized);
  });

  window.PokerApi = {
    get: function (url, config) {
      return http.get(url, config);
    },
    post: function (url, data, config) {
      return http.post(url, data || {}, config);
    },
    put: function (url, data) {
      return http.put(url, data || {});
    },
    del: function (url) {
      return http.delete(url);
    },
    download: function (url) {
      return http.get(url, { responseType: 'blob' }).then(function (response) {
        var disposition = response.headers['content-disposition'] || '';
        var match = /filename="?([^";]+)"?/.exec(disposition);
        return {
          blob: response.data,
          filename: match ? match[1] : 'download'
        };
      });
    },
    login: function (password) {
      return axios.post('/api/auth/login', { password: password }).then(function (response) {
        var body = response.data;
        if (!body || body.code !== 0) {
          throw new Error(body && body.message ? body.message : '登录失败');
        }
        PokerAuth.setToken(body.data.token);
        return body.data;
      }).catch(function (error) {
        if (error.response && error.response.data && error.response.data.message) {
          throw new Error(error.response.data.message);
        }
        throw error;
      });
    },
    logout: function () {
      var request = http.post('/api/auth/logout', {});
      PokerAuth.clear();
      return request.catch(function () { return null; });
    },
    public: {
      settings: function () {
        return http.get('/api/public/settings');
      },
      tournaments: function () {
        return http.get('/api/public/tournaments');
      },
      tournament: function (id) {
        return http.get('/api/public/tournaments/' + id);
      },
      clock: function (id) {
        return http.get('/api/public/clock/' + id);
      },
      health: function () {
        return http.get('/api/public/health');
      },
      network: function () {
        return http.get('/api/public/network');
      },
      registrationInfo: function (id) {
        return http.get('/api/public/tournaments/' + id + '/registration-info');
      },
      submitRegistration: function (id, payload) {
        return http.post('/api/public/tournaments/' + id + '/registrations', payload);
      },
      points: function (token) {
        return http.get('/api/public/points/' + encodeURIComponent(token));
      }
    }
  };
})();
