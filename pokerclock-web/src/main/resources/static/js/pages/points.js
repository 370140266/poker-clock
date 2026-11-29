/* 独立积分管理：用户、积分增减、流水与扫码查询 */
(function () {
  window.PokerPages = window.PokerPages || {};

  window.PokerPages.Points = {
    name: 'PointsPage',
    mixins: [Poker.uiMixin, Poker.adminPageMixin],
    data: function () {
      return {
        loading: false,
        keyword: '',
        users: [],
        userDialog: false,
        userSaving: false,
        userEditId: null,
        userForm: { name: '', phone: '', note: '', active: true },
        adjustDialog: false,
        adjustSaving: false,
        adjustUser: null,
        adjustForm: { delta: 10, reason: '' },
        historyDialog: false,
        historyLoading: false,
        historyUser: null,
        history: [],
        qrDialog: false,
        qrUser: null,
        qrUrl: '',
        qrError: ''
      };
    },
    computed: {
      totalPoints: function () {
        var total = 0;
        this.users.forEach(function (user) { total += Number(user.balance || 0); });
        return total;
      },
      activeUsers: function () {
        return this.users.filter(function (user) { return !!user.active; }).length;
      },
      totalTransactions: function () {
        var total = 0;
        this.users.forEach(function (user) { total += Number(user.transactionCount || 0); });
        return total;
      },
      previewBalance: function () {
        if (!this.adjustUser) return 0;
        return Number(this.adjustUser.balance || 0) + Number(this.adjustForm.delta || 0);
      }
    },
    mounted: function () {
      this.loadAll();
    },
    methods: {
      loadAll: function (silent) {
        if (!PokerAuth.isLoggedIn()) return;
        var self = this;
        if (!silent) this.loading = true;
        PokerApi.get('/api/points/users', { params: { keyword: this.keyword || undefined } }).then(function (list) {
          self.users = list || [];
        }).catch(function (error) {
          if (error.status !== 401) self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.loading = false;
        });
      },
      openCreate: function () {
        this.userEditId = null;
        this.userForm = { name: '', phone: '', note: '', active: true };
        this.userDialog = true;
      },
      openEdit: function (user) {
        this.userEditId = user.id;
        this.userForm = {
          name: user.name || '',
          phone: user.phone || '',
          note: user.note || '',
          active: !!user.active
        };
        this.userDialog = true;
      },
      submitUser: function () {
        var self = this;
        if (this.userSaving) return;
        var name = String(this.userForm.name || '').trim();
        if (!name) {
          this.$message.warning('请输入用户姓名');
          return;
        }
        var payload = {
          name: name,
          phone: String(this.userForm.phone || '').trim(),
          note: String(this.userForm.note || '').trim(),
          active: !!this.userForm.active
        };
        this.userSaving = true;
        var request = this.userEditId
          ? PokerApi.put('/api/points/users/' + this.userEditId, payload)
          : PokerApi.post('/api/points/users', payload);
        request.then(function () {
          self.$message.success(self.userEditId ? '用户信息已更新' : '用户已添加');
          self.userDialog = false;
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.userSaving = false;
        });
      },
      openAdjust: function (user) {
        this.adjustUser = user;
        this.adjustForm = { delta: 10, reason: '' };
        this.adjustDialog = true;
      },
      quickDelta: function (value) {
        this.adjustForm.delta = Number(this.adjustForm.delta || 0) + value;
      },
      submitAdjust: function () {
        var self = this;
        if (this.adjustSaving || !this.adjustUser) return;
        var delta = Number(this.adjustForm.delta);
        var reason = String(this.adjustForm.reason || '').trim();
        if (!delta) {
          this.$message.warning('积分变动值不能为 0');
          return;
        }
        if (!reason) {
          this.$message.warning('请填写积分变动原因');
          return;
        }
        this.adjustSaving = true;
        PokerApi.post('/api/points/users/' + this.adjustUser.id + '/adjust', {
          delta: delta,
          reason: reason
        }).then(function () {
          self.$message.success(delta > 0 ? '积分已增加' : '积分已扣减');
          self.adjustDialog = false;
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.adjustSaving = false;
        });
      },
      openHistory: function (user) {
        var self = this;
        this.historyUser = user;
        this.history = [];
        this.historyDialog = true;
        this.historyLoading = true;
        PokerApi.get('/api/points/users/' + user.id + '/transactions').then(function (list) {
          self.history = list || [];
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.historyLoading = false;
        });
      },
      openQr: function (user) {
        var self = this;
        this.qrUser = user;
        this.qrUrl = '';
        this.qrError = '';
        this.qrDialog = true;
        Poker.resolvePublicBaseUrl().then(function (base) {
          self.qrUrl = base + '/#/points/' + user.publicToken;
          self.$nextTick(function () {
            if (!Poker.renderQrCode(self.$refs.userQrBox, self.qrUrl, 232)) {
              self.qrError = '当前浏览器无法生成二维码，请直接复制链接。';
            }
          });
        }).catch(function () {
          self.qrError = '无法获取对外访问地址，请先在系统设置中填写“对外访问地址”。';
        });
      },
      copyQrUrl: function () {
        var self = this;
        if (!this.qrUrl) return;
        if (navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(this.qrUrl).then(function () {
            self.$message.success('链接已复制');
          }).catch(function () {
            self.$message.warning('复制失败，请手动选择链接');
          });
          return;
        }
        var input = document.createElement('textarea');
        input.value = this.qrUrl;
        document.body.appendChild(input);
        input.select();
        try {
          document.execCommand('copy');
          self.$message.success('链接已复制');
        } catch (e) {
          self.$message.warning('复制失败，请手动选择链接');
        }
        document.body.removeChild(input);
      },
      deltaClass: function (delta) {
        if (Number(delta) > 0) return 'text-green';
        if (Number(delta) < 0) return 'text-red';
        return 'muted';
      },
      deltaText: function (delta) {
        var value = Number(delta || 0);
        return value > 0 ? '+' + value : String(value);
      }
    },
    template: [
      '<div class="page">',
      '  <div class="page-toolbar">',
      '    <div class="toolbar-left">',
      '      <span class="page-title-inline">积分管理</span>',
      '      <span class="muted small">独立积分体系，与赛事名次积分互不影响</span>',
      '    </div>',
      '    <div class="toolbar-right">',
      '      <el-input v-model="keyword" size="small" clearable prefix-icon="el-icon-search" placeholder="搜索姓名 / 电话" style="width:200px" @keyup.enter.native="loadAll" @clear="loadAll"></el-input>',
      '      <el-button icon="el-icon-refresh" @click="loadAll" :disabled="loading">刷新</el-button>',
      '      <el-button type="primary" icon="el-icon-plus" @click="openCreate">添加用户</el-button>',
      '    </div>',
      '  </div>',
      '',
      '  <div class="grid-stats mb-12">',
      '    <div class="stat-card"><div class="stat-label">用户总数</div><div class="stat-value">{{ users.length }}</div><div class="stat-sub">含已停用账户</div></div>',
      '    <div class="stat-card"><div class="stat-label">启用用户</div><div class="stat-value green">{{ activeUsers }}</div><div class="stat-sub">可正常增减积分</div></div>',
      '    <div class="stat-card"><div class="stat-label">总积分</div><div class="stat-value gold">{{ fmtNumber(totalPoints) }}</div><div class="stat-sub">全部用户余额合计</div></div>',
      '    <div class="stat-card"><div class="stat-label">积分流水</div><div class="stat-value">{{ fmtNumber(totalTransactions) }}</div><div class="stat-sub">累计变动记录</div></div>',
      '  </div>',
      '',
      '  <div class="panel" v-loading="loading">',
      '    <div class="panel-header">',
      '      <div class="panel-title">积分用户</div>',
      '      <span class="muted small">用户扫码可查看自己的积分和流水，无需登录</span>',
      '    </div>',
      '    <el-table :data="users" size="small" stripe empty-text="还没有积分用户，点击右上角添加" max-height="620">',
      '      <el-table-column label="用户" min-width="150">',
      '        <template slot-scope="scope">',
      '          <div class="tournament-name-cell">',
      '            <span class="name">{{ scope.row.name }}</span>',
      '            <span class="sub">{{ scope.row.phone || "未留电话" }}</span>',
      '          </div>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="积分余额" width="130" align="right">',
      '        <template slot-scope="scope">',
      '          <span class="points-balance-cell">{{ fmtNumber(scope.row.balance) }}</span>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column prop="transactionCount" label="流水" width="80" align="center"></el-table-column>',
      '      <el-table-column label="状态" width="82" align="center">',
      '        <template slot-scope="scope">',
      '          <el-tag size="mini" :type="scope.row.active ? \'success\' : \'info\'">{{ scope.row.active ? "启用" : "停用" }}</el-tag>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="备注" min-width="150" show-overflow-tooltip>',
      '        <template slot-scope="scope"><span class="muted">{{ scope.row.note || "—" }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="添加时间" width="150">',
      '        <template slot-scope="scope"><span class="muted">{{ fmtDateTime(scope.row.createdAt) }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="操作" width="265" fixed="right">',
      '        <template slot-scope="scope">',
      '          <el-button type="text" size="mini" icon="el-icon-plus" @click="openAdjust(scope.row)">增减积分</el-button>',
      '          <el-button type="text" size="mini" @click="openHistory(scope.row)">流水</el-button>',
      '          <el-button type="text" size="mini" @click="openQr(scope.row)">二维码</el-button>',
      '          <el-button type="text" size="mini" @click="openEdit(scope.row)">编辑</el-button>',
      '        </template>',
      '      </el-table-column>',
      '    </el-table>',
      '  </div>',
      '',
      '  <el-dialog :title="userEditId ? \'编辑积分用户\' : \'添加积分用户\'" :visible.sync="userDialog" width="480px" append-to-body :close-on-click-modal="false">',
      '    <el-form label-width="82px" size="small">',
      '      <el-form-item label="姓名" required>',
      '        <el-input v-model="userForm.name" maxlength="50" placeholder="请输入姓名"></el-input>',
      '      </el-form-item>',
      '      <el-form-item label="电话">',
      '        <el-input v-model="userForm.phone" maxlength="30" placeholder="可选，仅管理员可见"></el-input>',
      '      </el-form-item>',
      '      <el-form-item label="备注">',
      '        <el-input v-model="userForm.note" type="textarea" :rows="2" maxlength="200" placeholder="可选"></el-input>',
      '      </el-form-item>',
      '      <el-form-item label="状态" v-if="userEditId">',
      '        <el-switch v-model="userForm.active" active-text="启用" inactive-text="停用"></el-switch>',
      '        <span class="muted small ml-8">停用后用户扫码页面暂时不可访问</span>',
      '      </el-form-item>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="userDialog = false">取消</el-button>',
      '      <el-button type="primary" :loading="userSaving" @click="submitUser">保存</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <el-dialog title="增减积分" :visible.sync="adjustDialog" width="470px" append-to-body :close-on-click-modal="false">',
      '    <div v-if="adjustUser" class="adjust-user-line">',
      '      <span class="strong">{{ adjustUser.name }}</span>',
      '      <span class="muted">当前余额 {{ fmtNumber(adjustUser.balance) }} 积分</span>',
      '    </div>',
      '    <el-form label-width="82px" size="small" v-if="adjustUser">',
      '      <el-form-item label="变动值" required>',
      '        <el-input-number v-model="adjustForm.delta" :step="1" :precision="0" controls-position="right" style="width:160px"></el-input-number>',
      '        <div class="quick-delta">',
      '          <el-button size="mini" @click="quickDelta(10)">+10</el-button>',
      '          <el-button size="mini" @click="quickDelta(50)">+50</el-button>',
      '          <el-button size="mini" @click="quickDelta(-10)">-10</el-button>',
      '          <el-button size="mini" @click="quickDelta(-50)">-50</el-button>',
      '        </div>',
      '      </el-form-item>',
      '      <el-form-item label="原因" required>',
      '        <el-input v-model="adjustForm.reason" maxlength="120" placeholder="例如：到场签到 / 活动奖励 / 兑换饮品"></el-input>',
      '      </el-form-item>',
      '      <el-form-item label="变更后">',
      '        <span :class="previewBalance < 0 ? \'text-red\' : \'text-gold\'" class="preview-balance">{{ fmtNumber(previewBalance) }} 积分</span>',
      '        <span v-if="previewBalance < 0" class="text-red small ml-8">余额不能为负</span>',
      '      </el-form-item>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="adjustDialog = false">取消</el-button>',
      '      <el-button type="primary" :loading="adjustSaving" :disabled="previewBalance < 0" @click="submitAdjust">确认调整</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <el-dialog :title="\'积分流水 · \' + (historyUser ? historyUser.name : \'\')" :visible.sync="historyDialog" width="620px" append-to-body>',
      '    <el-table :data="history" size="small" stripe v-loading="historyLoading" empty-text="暂无积分流水" max-height="440">',
      '      <el-table-column label="时间" width="155">',
      '        <template slot-scope="scope"><span class="muted">{{ fmtDateTime(scope.row.createdAt) }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column prop="reason" label="原因" min-width="180" show-overflow-tooltip></el-table-column>',
      '      <el-table-column label="变动" width="90" align="right">',
      '        <template slot-scope="scope"><span :class="deltaClass(scope.row.delta)" class="strong">{{ deltaText(scope.row.delta) }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="余额" width="90" align="right">',
      '        <template slot-scope="scope">{{ fmtNumber(scope.row.balanceAfter) }}</template>',
      '      </el-table-column>',
      '    </el-table>',
      '  </el-dialog>',
      '',
      '  <el-dialog title="用户积分二维码" :visible.sync="qrDialog" width="380px" append-to-body>',
      '    <div class="qr-dialog" v-if="qrUser">',
      '      <div class="qr-user-name">{{ qrUser.name }}</div>',
      '      <div class="qr-user-balance">当前 {{ fmtNumber(qrUser.balance) }} 积分</div>',
      '      <div class="qr-box" ref="userQrBox"></div>',
      '      <div v-if="qrError" class="text-red small">{{ qrError }}</div>',
      '      <div class="qr-url">{{ qrUrl || "正在生成链接…" }}</div>',
      '      <el-button size="small" icon="el-icon-document-copy" :disabled="!qrUrl" @click="copyQrUrl">复制查询链接</el-button>',
      '      <div class="muted small mt-12">用户用手机扫码后，可查看自己的积分和流水，不需要登录。</div>',
      '    </div>',
      '  </el-dialog>',
      '</div>'
    ].join('')
  };
})();
