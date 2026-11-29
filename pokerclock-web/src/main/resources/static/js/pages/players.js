/* 玩家管理：常客档案、累计战绩与历史明细 */
(function () {
  window.PokerPages = window.PokerPages || {};

  window.PokerPages.Players = {
    name: 'PlayersPage',
    mixins: [Poker.uiMixin, Poker.adminPageMixin],
    data: function () {
      var year = new Date().getFullYear();
      return {
        loading: false,
        list: [],
        keyword: '',
        year: '',
        years: this.buildYears(),
        dialogVisible: false,
        editingId: null,
        saving: false,
        form: { name: '', phone: '', note: '' },
        rules: {
          name: [{ required: true, message: '请输入玩家名称', trigger: 'blur' }]
        },
        historyVisible: false,
        historyLoading: false,
        historyPlayer: null,
        historyRows: []
      };
    },
    computed: {
      summary: function () {
        var games = 0;
        var wins = 0;
        var net = 0;
        var points = 0;
        this.list.forEach(function (item) {
          games += item.games || 0;
          wins += item.wins || 0;
          net += item.netCents || 0;
          points += item.points || 0;
        });
        return {
          players: this.list.length,
          games: games,
          wins: wins,
          net: net,
          points: points
        };
      },
      historyTotals: function () {
        var result = { entries: 0, prize: 0, bounty: 0, charge: 0, net: 0, points: 0 };
        this.historyRows.forEach(function (row) {
          result.entries += row.entries || 0;
          result.prize += row.prizeCents || 0;
          result.bounty += row.bountyCents || 0;
          result.charge += row.chargeCents || 0;
          result.net += row.netCents || 0;
          result.points += row.points || 0;
        });
        return result;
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
      queryUrl: function () {
        var parts = [];
        if (this.keyword && this.keyword.trim()) {
          parts.push('keyword=' + encodeURIComponent(this.keyword.trim()));
        }
        if (this.year) {
          parts.push('year=' + encodeURIComponent(this.year));
        }
        return '/api/players' + (parts.length ? '?' + parts.join('&') : '');
      },
      loadAll: function () {
        if (!PokerAuth.isLoggedIn()) return;
        var self = this;
        this.loading = true;
        PokerApi.get(this.queryUrl()).then(function (data) {
          self.list = data || [];
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.loading = false;
        });
      },
      openCreate: function () {
        this.editingId = null;
        this.form = { name: '', phone: '', note: '' };
        this.dialogVisible = true;
        this.$nextTick(function () {
          if (this.$refs.playerForm) this.$refs.playerForm.clearValidate();
        }.bind(this));
      },
      openEdit: function (row) {
        this.editingId = row.id;
        this.form = { name: row.name, phone: row.phone || '', note: row.note || '' };
        this.dialogVisible = true;
        this.$nextTick(function () {
          if (this.$refs.playerForm) this.$refs.playerForm.clearValidate();
        }.bind(this));
      },
      submit: function () {
        var self = this;
        this.$refs.playerForm.validate(function (valid) {
          if (!valid) return;
          self.saving = true;
          var request = self.editingId
            ? PokerApi.put('/api/players/' + self.editingId, self.form)
            : PokerApi.post('/api/players', self.form);
          request.then(function () {
            self.$message.success(self.editingId ? '玩家信息已更新' : '玩家已创建');
            self.dialogVisible = false;
            self.loadAll();
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          }).finally(function () {
            self.saving = false;
          });
        });
      },
      remove: function (row) {
        var self = this;
        this.$confirm('确定删除玩家「' + row.name + '」？有参赛记录的玩家不能删除。', '删除玩家', {
          type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
        }).then(function () {
          PokerApi.del('/api/players/' + row.id).then(function () {
            self.$message.success('玩家已删除');
            self.loadAll();
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          });
        }).catch(function () { });
      },
      openHistory: function (row) {
        var self = this;
        this.historyVisible = true;
        this.historyPlayer = row;
        this.historyRows = [];
        this.historyLoading = true;
        var url = '/api/players/' + row.id + '/history' + (this.year ? '?year=' + encodeURIComponent(this.year) : '');
        PokerApi.get(url).then(function (data) {
          self.historyRows = data || [];
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.historyLoading = false;
        });
      }
    },
    template: [
      '<div class="page">',
      '  <div class="grid-stats mb-12">',
      '    <div class="stat-card"><div class="stat-label">玩家档案</div><div class="stat-value">{{ summary.players }}</div><div class="stat-sub">当前筛选范围</div></div>',
      '    <div class="stat-card"><div class="stat-label">累计场次</div><div class="stat-value">{{ summary.games }}</div><div class="stat-sub">多报名按场次统计</div></div>',
      '    <div class="stat-card"><div class="stat-label">冠军次数</div><div class="stat-value green">{{ summary.wins }}</div><div class="stat-sub">所有玩家合计</div></div>',
      '    <div class="stat-card"><div class="stat-label">合计净收益</div><div class="stat-value" :class="summary.net >= 0 ? \'green\' : \'text-red\'">{{ fmtMoney(summary.net, $root.currencySymbol) }}</div><div class="stat-sub">含赏金收入</div></div>',
      '  </div>',
      '',
      '  <div class="panel">',
      '    <div class="page-toolbar">',
      '      <div class="toolbar-left">',
      '        <el-input v-model="keyword" class="filter-input" prefix-icon="el-icon-search" placeholder="搜索玩家姓名 / 电话" clearable @keyup.enter.native="loadAll"></el-input>',
      '        <el-select v-model="year" class="status-select" @change="loadAll">',
      '          <el-option v-for="item in years" :key="item.value" :label="item.label" :value="item.value"></el-option>',
      '        </el-select>',
      '        <el-button icon="el-icon-search" @click="loadAll">查询</el-button>',
      '      </div>',
      '      <div class="toolbar-right">',
      '        <el-button type="primary" icon="el-icon-plus" @click="openCreate">新增玩家</el-button>',
      '      </div>',
      '    </div>',
      '    <el-table :data="list" v-loading="loading" stripe size="medium" empty-text="暂无玩家">',
      '      <el-table-column label="玩家" min-width="160">',
      '        <template slot-scope="scope">',
      '          <div class="tournament-name-cell">',
      '            <span class="name">{{ scope.row.name }}</span>',
      '            <span class="sub">{{ scope.row.phone || "未留电话" }}</span>',
      '          </div>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column prop="note" label="备注" min-width="140" show-overflow-tooltip></el-table-column>',
      '      <el-table-column prop="games" label="场次" width="76" align="right"></el-table-column>',
      '      <el-table-column prop="entries" label="报名" width="76" align="right"></el-table-column>',
      '      <el-table-column label="冠军" width="76" align="right">',
      '        <template slot-scope="scope"><span :class="{ \'text-gold\': scope.row.wins > 0 }">{{ scope.row.wins || 0 }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column prop="cashes" label="进钱圈" width="86" align="right"></el-table-column>',
      '      <el-table-column label="总奖金" width="120" align="right">',
      '        <template slot-scope="scope"><span class="text-gold mono">{{ fmtMoney(scope.row.totalWinningsCents, $root.currencySymbol) }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="总投入" width="120" align="right">',
      '        <template slot-scope="scope"><span class="mono">{{ fmtMoney(scope.row.totalCostCents, $root.currencySymbol) }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="净收益" width="120" align="right">',
      '        <template slot-scope="scope">',
      '          <span :class="(scope.row.netCents || 0) >= 0 ? \'money-positive\' : \'money-negative\'">{{ fmtMoney(scope.row.netCents, $root.currencySymbol) }}</span>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column prop="points" label="积分" width="76" align="right"></el-table-column>',
      '      <el-table-column label="操作" width="150" fixed="right">',
      '        <template slot-scope="scope">',
      '          <div class="row-actions">',
      '            <el-button type="text" size="small" @click="openHistory(scope.row)">历史</el-button>',
      '            <el-button type="text" size="small" @click="openEdit(scope.row)">编辑</el-button>',
      '            <el-button type="text" size="small" class="text-red" @click="remove(scope.row)">删除</el-button>',
      '          </div>',
      '        </template>',
      '      </el-table-column>',
      '    </el-table>',
      '  </div>',
      '',
      '  <el-dialog :title="editingId ? \'编辑玩家\' : \'新增玩家\'" :visible.sync="dialogVisible" width="440px" append-to-body>',
      '    <el-form ref="playerForm" :model="form" :rules="rules" label-width="72px" size="small">',
      '      <el-form-item label="姓名" prop="name">',
      '        <el-input v-model="form.name" maxlength="30" placeholder="玩家姓名或昵称"></el-input>',
      '      </el-form-item>',
      '      <el-form-item label="电话">',
      '        <el-input v-model="form.phone" maxlength="30" placeholder="可选"></el-input>',
      '      </el-form-item>',
      '      <el-form-item label="备注">',
      '        <el-input v-model="form.note" type="textarea" :rows="2" maxlength="100" placeholder="可选"></el-input>',
      '      </el-form-item>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="dialogVisible = false">取消</el-button>',
      '      <el-button type="primary" :loading="saving" @click="submit">保存</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <el-dialog :title="(historyPlayer ? historyPlayer.name : \'\') + \' · 参赛历史\'" :visible.sync="historyVisible" width="860px" append-to-body>',
      '    <div class="ledger-summary" v-if="!historyLoading">',
      '      <div class="ledger-box"><div class="label">报名次数</div><div class="value">{{ historyTotals.entries }}</div></div>',
      '      <div class="ledger-box"><div class="label">奖金合计</div><div class="value text-gold">{{ fmtMoney(historyTotals.prize, $root.currencySymbol) }}</div></div>',
      '      <div class="ledger-box"><div class="label">赏金收入</div><div class="value text-green">{{ fmtMoney(historyTotals.bounty, $root.currencySymbol) }}</div></div>',
      '      <div class="ledger-box"><div class="label">净收益</div><div class="value" :class="historyTotals.net >= 0 ? \'text-green\' : \'text-red\'">{{ fmtMoney(historyTotals.net, $root.currencySymbol) }}</div></div>',
      '    </div>',
      '    <el-table :data="historyRows" v-loading="historyLoading" size="small" stripe empty-text="暂无完赛记录">',
      '      <el-table-column label="赛事" min-width="200">',
      '        <template slot-scope="scope">',
      '          <a href="javascript:void(0)" @click="$router.push(\'/tournaments/\' + scope.row.tournamentId)">{{ scope.row.tournamentName }}</a>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="结束时间" width="150">',
      '        <template slot-scope="scope">{{ fmtDateTime(scope.row.endTime) }}</template>',
      '      </el-table-column>',
      '      <el-table-column prop="entries" label="报名" width="64" align="right"></el-table-column>',
      '      <el-table-column label="最好名次" width="90" align="right">',
      '        <template slot-scope="scope"><span :class="{ \'text-gold\': scope.row.bestRank === 1 }">{{ scope.row.bestRank || \'--\' }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="奖金" width="100" align="right">',
      '        <template slot-scope="scope">{{ fmtMoney(scope.row.prizeCents, $root.currencySymbol) }}</template>',
      '      </el-table-column>',
      '      <el-table-column label="赏金" width="100" align="right">',
      '        <template slot-scope="scope">{{ fmtMoney(scope.row.bountyCents, $root.currencySymbol) }}</template>',
      '      </el-table-column>',
      '      <el-table-column label="投入" width="100" align="right">',
      '        <template slot-scope="scope">{{ fmtMoney(scope.row.chargeCents, $root.currencySymbol) }}</template>',
      '      </el-table-column>',
      '      <el-table-column label="净收益" width="110" align="right">',
      '        <template slot-scope="scope">',
      '          <span :class="(scope.row.netCents || 0) >= 0 ? \'money-positive\' : \'money-negative\'">{{ fmtMoney(scope.row.netCents, $root.currencySymbol) }}</span>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column prop="points" label="积分" width="70" align="right"></el-table-column>',
      '    </el-table>',
      '    <span slot="footer"><el-button @click="historyVisible = false">关闭</el-button></span>',
      '  </el-dialog>',
      '</div>'
    ].join('')
  };
})();
