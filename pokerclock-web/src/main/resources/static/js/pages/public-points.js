/* 用户扫码查看自己的积分：只读、匿名、不可猜测的 token */
(function () {
  window.PokerPages = window.PokerPages || {};

  window.PokerPages.PublicPoints = {
    name: 'PublicPointsPage',
    mixins: [Poker.uiMixin],
    data: function () {
      return {
        token: '',
        loading: false,
        error: '',
        info: null
      };
    },
    created: function () {
      this.token = this.$route && this.$route.params.token ? String(this.$route.params.token) : '';
    },
    mounted: function () {
      this.load();
    },
    methods: {
      load: function () {
        var self = this;
        if (!this.token) {
          this.error = '积分查询链接无效';
          return;
        }
        this.loading = true;
        this.error = '';
        PokerApi.public.points(this.token).then(function (info) {
          self.info = info || null;
          if (!self.info) self.error = '积分账户不存在';
        }).catch(function (error) {
          self.error = Poker.errorMessage(error);
        }).finally(function () {
          self.loading = false;
        });
      },
      deltaClass: function (delta) {
        if (Number(delta) > 0) return 'is-plus';
        if (Number(delta) < 0) return 'is-minus';
        return '';
      },
      deltaText: function (delta) {
        var value = Number(delta || 0);
        return value > 0 ? '+' + value : String(value);
      }
    },
    template: [
      '<div class="public-page public-points-page">',
      '  <div class="public-page-inner">',
      '    <div class="public-brand">',
      '      <div class="brand-mark">♠</div>',
      '      <div>',
      '        <div class="public-brand-name">{{ $root.clubName || "PokerClock 俱乐部" }}</div>',
      '        <div class="public-brand-sub">积分查询</div>',
      '      </div>',
      '    </div>',
      '',
      '    <div class="public-card" v-loading="loading">',
      '      <div v-if="error" class="public-empty">',
      '        <div class="public-empty-icon">♠</div>',
      '        <div>{{ error }}</div>',
      '        <el-button size="small" type="primary" plain @click="load">重新加载</el-button>',
      '      </div>',
      '',
      '      <template v-else-if="info">',
      '        <div class="points-hero">',
      '          <div class="points-hero-label">积分账户</div>',
      '          <div class="points-hero-name">{{ info.name }}</div>',
      '          <div class="points-hero-balance">',
      '            <span class="points-number">{{ fmtNumber(info.balance) }}</span>',
      '            <span class="points-unit">积分</span>',
      '          </div>',
      '          <div class="points-hero-sub">加入时间 {{ fmtDate(info.createdAt) }}</div>',
      '        </div>',
      '',
      '        <div class="points-history-head">',
      '          <div class="panel-title">积分记录</div>',
      '          <span class="muted small">最近 {{ (info.transactions || []).length }} 条</span>',
      '        </div>',
      '        <div class="points-history" v-if="info.transactions && info.transactions.length">',
      '          <div class="points-history-row" v-for="item in info.transactions" :key="item.id">',
      '            <div class="points-history-main">',
      '              <div class="points-history-reason">{{ item.reason || "积分调整" }}</div>',
      '              <div class="points-history-time">{{ fmtDateTime(item.createdAt) }}</div>',
      '            </div>',
      '            <div class="points-history-side">',
      '              <div class="points-delta" :class="deltaClass(item.delta)">{{ deltaText(item.delta) }}</div>',
      '              <div class="points-after">余额 {{ fmtNumber(item.balanceAfter) }}</div>',
      '            </div>',
      '          </div>',
      '        </div>',
      '        <div v-else class="public-empty public-empty-small">',
      '          <div>暂无积分记录</div>',
      '        </div>',
      '      </template>',
      '    </div>',
      '',
      '    <div class="public-foot">此页面为只读查询，积分变动以俱乐部记录为准</div>',
      '  </div>',
      '</div>'
    ].join('')
  };
})();
