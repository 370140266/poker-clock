/* 根实例：布局、登录状态与全局通知 */
(function () {
  var app = new Vue({
    el: '#app',
    router: PokerRouter,
    template: '#app-template',
    data: function () {
      return {
        admin: PokerAuth.isLoggedIn(),
        cinema: false,
        loginVisible: false,
        password: '',
        loggingIn: false,
        loginError: '',
        pendingRedirect: null,
        clubName: 'PokerClock 俱乐部',
        currencySymbol: '¥',
        healthOk: true,
        currentTimeText: '',
        clockTimer: null,
        healthTimer: null
      };
    },
    computed: {
      pageTitle: function () {
        return this.$route.meta && this.$route.meta.title ? this.$route.meta.title : 'PokerClock';
      },
      bare: function () {
        return !!(this.$route.meta && this.$route.meta.bare);
      },
      activeMenu: function () {
        var path = this.$route.path || '';
        var prefixes = ['/tournaments', '/players', '/points', '/history', '/tools', '/templates', '/settings', '/clock'];
        for (var i = 0; i < prefixes.length; i++) {
          if (path.indexOf(prefixes[i]) === 0) return prefixes[i];
        }
        return '/clock';
      }
    },
    watch: {
      '$route': function (to) {
        this.handleRoute(to);
      }
    },
    mounted: function () {
      var self = this;
      this.updateClockText();
      this.clockTimer = window.setInterval(function () {
        self.updateClockText();
      }, 1000);
      this.checkHealth();
      this.healthTimer = window.setInterval(function () {
        self.checkHealth();
      }, 60000);
      EventBus.$on('unauthorized', this.handleUnauthorized);
      EventBus.$on('settings:changed', function (settings) {
        if (settings) {
          self.clubName = settings.clubName || self.clubName;
          self.currencySymbol = settings.currencySymbol || self.currencySymbol;
        }
      });
      EventBus.$on('open-login', function (redirect) {
        self.openLogin(redirect);
      });
      window.PokerOpenLogin = function (redirect) {
        self.openLogin(redirect);
      };
      this.loadSettings();
      this.handleRoute(this.$route);
    },
    beforeDestroy: function () {
      window.clearInterval(this.clockTimer);
      window.clearInterval(this.healthTimer);
    },
    methods: {
      updateClockText: function () {
        var now = new Date();
        var pad = function (n) { return n < 10 ? '0' + n : String(n); };
        this.currentTimeText = now.getFullYear() + '-' + pad(now.getMonth() + 1) + '-' + pad(now.getDate())
          + ' ' + pad(now.getHours()) + ':' + pad(now.getMinutes()) + ':' + pad(now.getSeconds());
      },
      loadSettings: function () {
        var self = this;
        PokerApi.public.settings().then(function (data) {
          if (data) {
            self.clubName = data.clubName || self.clubName;
            self.currencySymbol = data.currencySymbol || self.currencySymbol;
          }
        }).catch(function () { });
      },
      checkHealth: function () {
        var self = this;
        PokerApi.public.health().then(function () {
          self.healthOk = true;
        }).catch(function () {
          self.healthOk = false;
        });
      },
      handleRoute: function (to) {
        if (!to) return;
        this.cinema = false;
        if (to.query && to.query.login === '1') {
          var redirect = to.query.redirect || '/tournaments';
          this.pendingRedirect = redirect;
          this.loginVisible = true;
        }
      },
      openLogin: function (redirect) {
        if (this.admin) return;
        this.pendingRedirect = redirect || (this.$route.meta && this.$route.meta.admin ? this.$route.fullPath : null);
        this.loginError = '';
        this.password = '';
        this.loginVisible = true;
      },
      submitLogin: function () {
        var self = this;
        if (!this.password) {
          this.loginError = '请输入管理员口令';
          return;
        }
        this.loggingIn = true;
        this.loginError = '';
        PokerApi.login(this.password).then(function () {
          self.admin = true;
          self.loggingIn = false;
          self.loginVisible = false;
          self.password = '';
          self.$message.success('管理员登录成功');
          EventBus.$emit('auth:login');
          var target = self.pendingRedirect;
          self.pendingRedirect = null;
          if (target) {
            self.$router.replace(target).catch(function () { });
          }
        }).catch(function (error) {
          self.loggingIn = false;
          self.loginError = error.message || '登录失败';
        });
      },
      onLoginDialogClosed: function () {
        this.password = '';
        this.loginError = '';
      },
      handleUnauthorized: function () {
        this.admin = false;
        if (this.loginVisible) return;
        this.openLogin(this.$route.meta && this.$route.meta.admin ? this.$route.fullPath : null);
      },
      handleAdminCommand: function (command) {
        if (command === 'logout') {
          this.logout();
        } else if (command === 'settings') {
          this.$router.push('/settings').catch(function () { });
        }
      },
      logout: function () {
        var self = this;
        PokerApi.logout().then(function () {
          self.admin = false;
          EventBus.$emit('auth:logout');
          self.$message.success('已退出登录');
          if (self.$route.meta && self.$route.meta.admin) {
            self.$router.replace('/clock').catch(function () { });
          }
        });
      },
      goClock: function () {
        this.$router.push('/clock').catch(function () { });
      },
      exitCinema: function () {
        this.cinema = false;
        if (document.fullscreenElement && document.exitFullscreen) {
          document.exitFullscreen().catch(function () { });
        }
      }
    }
  });

  window.PokerRoot = app;
})();
