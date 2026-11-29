/* 全局工具函数与共享 Vue 混入（无需构建） */
(function () {
  window.EventBus = new Vue();

  function pad(value) {
    return value < 10 ? '0' + value : String(value);
  }

  function fmtNumber(value) {
    if (value === null || value === undefined || isNaN(Number(value))) return '0';
    return Number(value).toLocaleString('zh-CN');
  }

  function fmtMoney(cents, symbol) {
    var value = cents === null || cents === undefined ? 0 : Number(cents);
    var text = (value / 100).toLocaleString('zh-CN', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    });
    return (symbol || '¥') + text;
  }

  function fmtMoneyPlain(cents) {
    var value = cents === null || cents === undefined ? 0 : Number(cents);
    return (value / 100).toLocaleString('zh-CN', {
      minimumFractionDigits: 2,
      maximumFractionDigits: 2
    });
  }

  function fmtDuration(ms) {
    if (ms === null || ms === undefined) return '--:--';
    var total = Math.max(0, Math.ceil(Number(ms) / 1000));
    var hours = Math.floor(total / 3600);
    var minutes = Math.floor((total % 3600) / 60);
    var seconds = total % 60;
    return hours > 0 ? hours + ':' + pad(minutes) + ':' + pad(seconds)
      : pad(minutes) + ':' + pad(seconds);
  }

  function fmtTime(ms) {
    if (!ms) return '--';
    var date = new Date(Number(ms));
    return pad(date.getHours()) + ':' + pad(date.getMinutes()) + ':' + pad(date.getSeconds());
  }

  function fmtShortTime(ms) {
    if (!ms) return '--';
    var date = new Date(Number(ms));
    return pad(date.getHours()) + ':' + pad(date.getMinutes());
  }

  function fmtDate(ms) {
    if (!ms) return '--';
    var date = new Date(Number(ms));
    return date.getFullYear() + '-' + pad(date.getMonth() + 1) + '-' + pad(date.getDate());
  }

  function fmtDateTime(ms) {
    if (!ms) return '--';
    return fmtDate(ms) + ' ' + fmtShortTime(ms);
  }

  function secondsToLabel(seconds) {
    if (!seconds && seconds !== 0) return '--';
    var minutes = Math.floor(seconds / 60);
    var rest = seconds % 60;
    return rest === 0 ? minutes + ' 分钟' : minutes + ' 分 ' + rest + ' 秒';
  }

  function errorMessage(error) {
    if (!error) return '操作失败';
    return error.message || String(error);
  }

  function statusText(status) {
    return {
      DRAFT: '草稿', RUNNING: '进行中', FINISHED: '已结束', CANCELLED: '已取消',
      IDLE: '待开始', PAUSED: '已暂停', OVERTIME: '加时中',
      ACTIVE: '在场', ELIMINATED: '已淘汰', REENTERED: '已重新报名',
      PENDING: '待审核', APPROVED: '已通过', REJECTED: '已拒绝'
    }[status] || status || '--';
  }

  function statusType(status) {
    return {
      DRAFT: 'info', RUNNING: 'success', FINISHED: 'warning', CANCELLED: 'danger',
      IDLE: 'info', PAUSED: 'warning', OVERTIME: 'danger',
      ACTIVE: 'success', ELIMINATED: 'danger', REENTERED: 'info',
      PENDING: 'warning', APPROVED: 'success', REJECTED: 'danger'
    }[status] || 'info';
  }

  function categoryText(category) {
    return {
      BUY_IN: '买入', REENTRY: '再报名', REBUY: '重买', ADD_ON: 'Add-on',
      FEE: '服务费', BOUNTY: '赏金', FOOD: '餐费', PRIZE: '奖金',
      BOUNTY_WIN: '赏金收入', REFUND: '退款'
    }[category] || category || '--';
  }

  function categoryType(category) {
    return {
      BUY_IN: 'info', REENTRY: 'info', REBUY: 'info', ADD_ON: 'info',
      FEE: 'warning', BOUNTY: 'danger', FOOD: 'warning', PRIZE: 'success',
      BOUNTY_WIN: 'success', REFUND: 'info'
    }[category] || 'info';
  }

  function eventType(type) {
    return {
      TIMER: '计时', LEVEL: '级别', ENTRY: '报名', REBUY: '重买', ADDON: 'Add-on',
      ELIMINATE: '淘汰', UNDO: '撤销', SEAT: '座位', TOURNAMENT: '赛事', LEDGER: '记账'
    }[type] || type || '动态';
  }

  function parseMoneyToCents(value) {
    if (value === null || value === undefined || value === '') return 0;
    return Math.round(Number(value) * 100);
  }

  function centsToYuan(value) {
    var cents = value === null || value === undefined ? 0 : Number(value);
    return Math.round(cents) / 100;
  }

  function downloadBlob(blob, filename) {
    var url = window.URL.createObjectURL(blob);
    var link = document.createElement('a');
    link.href = url;
    link.download = filename || 'download';
    document.body.appendChild(link);
    link.click();
    document.body.removeChild(link);
    window.setTimeout(function () { window.URL.revokeObjectURL(url); }, 1000);
  }

  function trimTrailingSlash(value) {
    return String(value || '').replace(/\/+$/, '');
  }

  /**
   * 二维码里必须是一个手机能访问的地址。管理端如果通过 localhost 打开，
   * 则使用服务端探测到的局域网地址；也可以在系统设置里配置 publicBaseUrl。
   */
  function resolvePublicBaseUrl() {
    var origin = window.location.origin;
    var local = /^(localhost|127\.0\.0\.1|0\.0\.0\.0|::1)$/i.test(window.location.hostname || '');
    var settingsPromise = window.PokerAuth && PokerAuth.isLoggedIn()
      ? PokerApi.get('/api/settings').catch(function () { return {}; })
      : Promise.resolve({});
    return settingsPromise.then(function (settings) {
      var configured = settings && settings.publicBaseUrl ? String(settings.publicBaseUrl).trim() : '';
      if (configured) return trimTrailingSlash(configured);
      if (!local) return trimTrailingSlash(origin);
      return PokerApi.public.network().then(function (info) {
        return trimTrailingSlash((info && info.lanBaseUrl) || origin);
      }).catch(function () {
        return trimTrailingSlash(origin);
      });
    }).catch(function () {
      return trimTrailingSlash(origin);
    });
  }

  function renderQrCode(container, text, size) {
    if (!container || !window.QRCode) return false;
    container.innerHTML = '';
    try {
      new window.QRCode(container, {
        text: text,
        width: size || 232,
        height: size || 232,
        colorDark: '#0b120f',
        colorLight: '#ffffff',
        correctLevel: window.QRCode.CorrectLevel
          ? window.QRCode.CorrectLevel.M : 1
      });
      return true;
    } catch (e) {
      container.innerHTML = '<div class="qr-error">二维码生成失败</div>';
      return false;
    }
  }

  var adminPageMixin = {
    mounted: function () {
      var self = this;
      this.__pokerAuthHandler = function () {
        if (typeof self.loadAll === 'function') {
          self.loadAll();
        }
      };
      EventBus.$on('auth:login', this.__pokerAuthHandler);
    },
    beforeDestroy: function () {
      if (this.__pokerAuthHandler) {
        EventBus.$off('auth:login', this.__pokerAuthHandler);
      }
    }
  };

  var uiMixin = {
    methods: {
      fmtNumber: fmtNumber,
      fmtMoney: fmtMoney,
      fmtMoneyPlain: fmtMoneyPlain,
      fmtDuration: fmtDuration,
      fmtTime: fmtTime,
      fmtShortTime: fmtShortTime,
      fmtDate: fmtDate,
      fmtDateTime: fmtDateTime,
      secondsToLabel: secondsToLabel,
      errorMessage: errorMessage,
      statusText: statusText,
      statusType: statusType,
      categoryText: categoryText,
      categoryType: categoryType,
      eventType: eventType,
      parseMoneyToCents: parseMoneyToCents,
      centsToYuan: centsToYuan,
      downloadBlob: downloadBlob
    }
  };

  window.Poker = {
    fmtNumber: fmtNumber,
    fmtMoney: fmtMoney,
    fmtMoneyPlain: fmtMoneyPlain,
    fmtDuration: fmtDuration,
    fmtTime: fmtTime,
    fmtShortTime: fmtShortTime,
    fmtDate: fmtDate,
    fmtDateTime: fmtDateTime,
    secondsToLabel: secondsToLabel,
    errorMessage: errorMessage,
    statusText: statusText,
    statusType: statusType,
    categoryText: categoryText,
    categoryType: categoryType,
    eventType: eventType,
    parseMoneyToCents: parseMoneyToCents,
    centsToYuan: centsToYuan,
    downloadBlob: downloadBlob,
    resolvePublicBaseUrl: resolvePublicBaseUrl,
    renderQrCode: renderQrCode,
    adminPageMixin: adminPageMixin,
    uiMixin: uiMixin,
    cardRanks: ['A', 'K', 'Q', 'J', 'T', '9', '8', '7', '6', '5', '4', '3', '2'],
    cardSuits: [
      { code: 's', symbol: '♠', name: '黑桃', color: 'black' },
      { code: 'h', symbol: '♥', name: '红心', color: 'red' },
      { code: 'd', symbol: '♦', name: '方块', color: 'red' },
      { code: 'c', symbol: '♣', name: '梅花', color: 'black' }
    ]
  };
})();
