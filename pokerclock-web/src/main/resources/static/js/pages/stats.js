/* 历史与统计：赛季概览、排行榜、完赛记录与 CSV 导出 */
(function () {
  window.PokerPages = window.PokerPages || {};

  window.PokerPages.Stats = {
    name: 'StatsPage',
    mixins: [Poker.uiMixin, Poker.adminPageMixin],
    data: function () {
      return {
        loading: false,
        year: String(new Date().getFullYear()),
        years: this.buildYears(),
        overview: {},
        leaderboard: [],
        finishedTournaments: [],
        topThree: []
      };
    },
    computed: {
      yearLabel: function () {
        return this.year ? this.year + ' 赛季' : '全部年份';
      },
      filteredTournaments: function () {
        var year = this.year;
        if (!year) return this.finishedTournaments;
        return this.finishedTournaments.filter(function (item) {
          if (!item.endTime) return false;
          return String(new Date(Number(item.endTime)).getFullYear()) === String(year);
        });
      },
      totals: function () {
        var entries = 0;
        var prize = 0;
        var net = 0;
        this.leaderboard.forEach(function (row) {
          entries += row.entries || 0;
          prize += row.winningsCents || 0;
          net += row.netCents || 0;
        });
        return { entries: entries, prize: prize, net: net };
      }
    },
    mounted: function () {
      this.loadAll();
    },
    methods: {
      buildYears: function () {
        var current = new Date().getFullYear();
        var years = [{ label: '全部年份', value: '' }];
        for (var i = 0; i < 5; i++) {
          years.push({ label: (current - i) + ' 年', value: String(current - i) });
        }
        return years;
      },
      yearQuery: function (prefix) {
        return this.year ? prefix + 'year=' + encodeURIComponent(this.year) : prefix.replace(/\?$/, '');
      },
      loadAll: function () {
        if (!PokerAuth.isLoggedIn()) return;
        var self = this;
        this.loading = true;
        var overviewUrl = this.year ? '/api/stats/overview?year=' + encodeURIComponent(this.year) : '/api/stats/overview';
        var boardUrl = this.year ? '/api/stats/leaderboard?year=' + encodeURIComponent(this.year) : '/api/stats/leaderboard';
        Promise.all([
          PokerApi.get(overviewUrl),
          PokerApi.get(boardUrl),
          PokerApi.get('/api/tournaments?status=FINISHED')
        ]).then(function (results) {
          self.overview = results[0] || {};
          self.leaderboard = results[1] || [];
          self.finishedTournaments = results[2] || [];
          self.topThree = self.leaderboard.slice(0, 3);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.loading = false;
        });
      },
      exportCsv: function () {
        var self = this;
        var url = this.year ? '/api/stats/leaderboard/export?year=' + encodeURIComponent(this.year) : '/api/stats/leaderboard/export';
        PokerApi.download(url).then(function (file) {
          Poker.downloadBlob(file.blob, '排行榜-' + (self.year || '全部') + '.csv');
          self.$message.success('CSV 已开始下载');
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        });
      },
      printPage: function () {
        window.print();
      },
      rankClass: function (rank) {
        if (rank === 1) return 'text-gold';
        if (rank === 2) return 'text-blue';
        if (rank === 3) return 'text-green';
        return '';
      },
      roiText: function (value) {
        if (value === null || value === undefined) return '--';
        return (Number(value) >= 0 ? '+' : '') + Number(value).toFixed(1) + '%';
      }
    },
    template: [
      '<div class="page">',
      '  <div class="page-toolbar no-print">',
      '    <div class="toolbar-left">',
      '      <el-select v-model="year" style="width:150px" @change="loadAll">',
      '        <el-option v-for="item in years" :key="item.value" :label="item.label" :value="item.value"></el-option>',
      '      </el-select>',
      '      <span class="muted small">{{ yearLabel }} · 仅统计已结束赛事</span>',
      '    </div>',
      '    <div class="toolbar-right">',
      '      <el-button icon="el-icon-printer" @click="printPage">打印</el-button>',
      '      <el-button icon="el-icon-download" @click="exportCsv">导出 CSV</el-button>',
      '      <el-button type="primary" icon="el-icon-refresh" @click="loadAll">刷新</el-button>',
      '    </div>',
      '  </div>',
      '',
      '  <div class="grid-stats mb-12" v-loading="loading">',
      '    <div class="stat-card"><div class="stat-label">完赛场次</div><div class="stat-value">{{ overview.tournamentsFinished || 0 }}</div><div class="stat-sub">进行中 {{ overview.tournamentsRunning || 0 }} 场</div></div>',
      '    <div class="stat-card"><div class="stat-label">累计报名</div><div class="stat-value">{{ overview.totalEntries || 0 }}</div><div class="stat-sub">玩家 {{ overview.totalPlayers || 0 }} 人</div></div>',
      '    <div class="stat-card"><div class="stat-label">总奖池</div><div class="stat-value gold">{{ fmtMoney(overview.totalPrizePoolCents, $root.currencySymbol) }}</div><div class="stat-sub">赏金池 {{ fmtMoney(overview.totalBountyCents, $root.currencySymbol) }}</div></div>',
      '    <div class="stat-card"><div class="stat-label">主办方服务费</div><div class="stat-value">{{ fmtMoney(overview.totalFeeCents, $root.currencySymbol) }}</div><div class="stat-sub">不含玩家奖池</div></div>',
      '    <div class="stat-card"><div class="stat-label">平均时长</div><div class="stat-value">{{ overview.avgDurationMinutes || 0 }} <small class="muted">分钟</small></div><div class="stat-sub">单场平均</div></div>',
      '  </div>',
      '',
      '  <div class="panel">',
      '    <div class="panel-header">',
      '      <div class="panel-title">{{ yearLabel }} 排行榜</div>',
      '      <div class="muted small">{{ leaderboard.length }} 位玩家 · 积分按名次计算</div>',
      '    </div>',
      '    <div class="grid-stats mb-12" v-if="topThree.length">',
      '      <div class="stat-card" v-for="row in topThree" :key="row.playerId">',
      '        <div class="stat-label">{{ row.rank === 1 ? "冠军" : row.rank === 2 ? "亚军" : "季军" }} · {{ row.playerName }}</div>',
      '        <div class="stat-value" :class="rankClass(row.rank)">{{ row.points }} <small class="muted">分</small></div>',
      '        <div class="stat-sub">{{ row.games }} 场 · 冠军 {{ row.wins }} 次 · 净收益 {{ fmtMoney(row.netCents, $root.currencySymbol) }}</div>',
      '      </div>',
      '    </div>',
      '    <el-table :data="leaderboard" v-loading="loading" stripe size="medium" empty-text="暂无统计数据">',
      '      <el-table-column label="#" width="60" align="center">',
      '        <template slot-scope="scope"><span :class="rankClass(scope.row.rank)">{{ scope.row.rank }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column prop="playerName" label="玩家" min-width="150"></el-table-column>',
      '      <el-table-column prop="games" label="场次" width="76" align="right"></el-table-column>',
      '      <el-table-column prop="entries" label="报名" width="76" align="right"></el-table-column>',
      '      <el-table-column label="冠军" width="76" align="right">',
      '        <template slot-scope="scope"><span :class="{ \'text-gold\': scope.row.wins > 0 }">{{ scope.row.wins || 0 }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column prop="cashes" label="进钱圈" width="84" align="right"></el-table-column>',
      '      <el-table-column label="总奖金" width="130" align="right">',
      '        <template slot-scope="scope"><span class="text-gold mono">{{ fmtMoney(scope.row.winningsCents, $root.currencySymbol) }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="总投入" width="120" align="right">',
      '        <template slot-scope="scope">{{ fmtMoney(scope.row.costCents, $root.currencySymbol) }}</template>',
      '      </el-table-column>',
      '      <el-table-column label="净收益" width="130" align="right">',
      '        <template slot-scope="scope">',
      '          <span :class="(scope.row.netCents || 0) >= 0 ? \'money-positive\' : \'money-negative\'">{{ fmtMoney(scope.row.netCents, $root.currencySymbol) }}</span>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="ROI" width="100" align="right">',
      '        <template slot-scope="scope">',
      '          <span :class="(scope.row.roiPct || 0) >= 0 ? \'money-positive\' : \'money-negative\'">{{ roiText(scope.row.roiPct) }}</span>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="积分" width="90" align="right" fixed="right">',
      '        <template slot-scope="scope"><span class="text-gold strong">{{ scope.row.points }}</span></template>',
      '      </el-table-column>',
      '    </el-table>',
      '    <div class="muted small mt-12" v-if="leaderboard.length">',
      '      合计报名 {{ totals.entries }} 次，奖金 {{ fmtMoney(totals.prize, $root.currencySymbol) }}，玩家净收益合计 {{ fmtMoney(totals.net, $root.currencySymbol) }}。',
      '    </div>',
      '  </div>',
      '',
      '  <div class="panel">',
      '    <div class="panel-header">',
      '      <div class="panel-title">完赛记录</div>',
      '      <span class="muted small">{{ filteredTournaments.length }} 场</span>',
      '    </div>',
      '    <el-table :data="filteredTournaments" v-loading="loading" stripe size="medium" empty-text="暂无完赛记录">',
      '      <el-table-column label="赛事" min-width="220">',
      '        <template slot-scope="scope">',
      '          <a href="javascript:void(0)" @click="$router.push(\'/tournaments/\' + scope.row.id)">{{ scope.row.name }}</a>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="结束时间" width="160">',
      '        <template slot-scope="scope">{{ fmtDateTime(scope.row.endTime) }}</template>',
      '      </el-table-column>',
      '      <el-table-column label="报名" width="80" align="right">',
      '        <template slot-scope="scope">{{ scope.row.entriesTotal || 0 }}</template>',
      '      </el-table-column>',
      '      <el-table-column label="奖池" width="130" align="right">',
      '        <template slot-scope="scope"><span class="text-gold">{{ fmtMoney(scope.row.prizePoolCents, scope.row.currencySymbol) }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="赏金池" width="130" align="right">',
      '        <template slot-scope="scope">{{ fmtMoney(scope.row.bountyPoolCents, scope.row.currencySymbol) }}</template>',
      '      </el-table-column>',
      '      <el-table-column label="买入" width="110" align="right">',
      '        <template slot-scope="scope">{{ fmtMoney(scope.row.buyInCents, scope.row.currencySymbol) }}</template>',
      '      </el-table-column>',
      '      <el-table-column label="操作" width="90" fixed="right">',
      '        <template slot-scope="scope">',
      '          <el-button type="text" size="small" @click="$router.push(\'/tournaments/\' + scope.row.id)">查看</el-button>',
      '        </template>',
      '      </el-table-column>',
      '    </el-table>',
      '  </div>',
      '</div>'
    ].join('')
  };
})();
