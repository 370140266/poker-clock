/* 系统设置：俱乐部信息、默认赛事参数与数据库备份 */
(function () {
  window.PokerPages = window.PokerPages || {};

  window.PokerPages.Settings = {
    name: 'SettingsPage',
    mixins: [Poker.uiMixin, Poker.adminPageMixin],
    data: function () {
      return {
        loading: false,
        saving: false,
        backupLoading: false,
        form: {
          clubName: 'PokerClock 俱乐部',
          currencySymbol: '¥',
          publicBaseUrl: '',
          defaultBuyInYuan: 100,
          defaultFeeYuan: 0,
          defaultBountyYuan: 0,
          defaultAddOnYuan: 50,
          defaultAddOnChips: 5000,
          defaultStartingStack: 10000,
          defaultTableCount: 2,
          defaultSeatsPerTable: 9,
          defaultLateEntryUntilLevel: 6,
          defaultMaxReentries: 2,
          defaultRebuyUntilLevel: 8,
          defaultAddonUntilLevel: 6
        }
      };
    },
    computed: {
      entryTotalCents: function () {
        return Poker.parseMoneyToCents(this.form.defaultBuyInYuan)
          + Poker.parseMoneyToCents(this.form.defaultFeeYuan)
          + Poker.parseMoneyToCents(this.form.defaultBountyYuan);
      }
    },
    mounted: function () {
      this.loadAll();
    },
    methods: {
      loadAll: function () {
        if (!PokerAuth.isLoggedIn()) return;
        var self = this;
        this.loading = true;
        PokerApi.get('/api/settings').then(function (data) {
          self.applySettings(data || {});
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.loading = false;
        });
      },
      applySettings: function (data) {
        var form = this.form;
        form.clubName = data.clubName || form.clubName;
        form.currencySymbol = data.currencySymbol || form.currencySymbol;
        form.publicBaseUrl = data.publicBaseUrl || '';
        form.defaultBuyInYuan = Poker.centsToYuan(data.defaultBuyInCents);
        form.defaultFeeYuan = Poker.centsToYuan(data.defaultFeeCents);
        form.defaultBountyYuan = Poker.centsToYuan(data.defaultBountyCents);
        form.defaultAddOnYuan = Poker.centsToYuan(data.defaultAddOnCents);
        form.defaultAddOnChips = this.parseInt(data.defaultAddOnChips, form.defaultAddOnChips);
        form.defaultStartingStack = this.parseInt(data.defaultStartingStack, form.defaultStartingStack);
        form.defaultTableCount = this.parseInt(data.defaultTableCount, form.defaultTableCount);
        form.defaultSeatsPerTable = this.parseInt(data.defaultSeatsPerTable, form.defaultSeatsPerTable);
        form.defaultLateEntryUntilLevel = this.parseInt(data.defaultLateEntryUntilLevel, form.defaultLateEntryUntilLevel);
        form.defaultMaxReentries = this.parseInt(data.defaultMaxReentries, form.defaultMaxReentries);
        form.defaultRebuyUntilLevel = this.parseInt(data.defaultRebuyUntilLevel, form.defaultRebuyUntilLevel);
        form.defaultAddonUntilLevel = this.parseInt(data.defaultAddonUntilLevel, form.defaultAddonUntilLevel);
      },
      parseInt: function (value, fallback) {
        var parsed = parseInt(value, 10);
        return isNaN(parsed) ? fallback : parsed;
      },
      buildPayload: function () {
        return {
          clubName: this.form.clubName.trim(),
          currencySymbol: this.form.currencySymbol.trim(),
          publicBaseUrl: (this.form.publicBaseUrl || '').trim().replace(/\/+$/, ''),
          defaultBuyInCents: String(Poker.parseMoneyToCents(this.form.defaultBuyInYuan)),
          defaultFeeCents: String(Poker.parseMoneyToCents(this.form.defaultFeeYuan)),
          defaultBountyCents: String(Poker.parseMoneyToCents(this.form.defaultBountyYuan)),
          defaultAddOnCents: String(Poker.parseMoneyToCents(this.form.defaultAddOnYuan)),
          defaultAddOnChips: String(this.form.defaultAddOnChips),
          defaultStartingStack: String(this.form.defaultStartingStack),
          defaultTableCount: String(this.form.defaultTableCount),
          defaultSeatsPerTable: String(this.form.defaultSeatsPerTable),
          defaultLateEntryUntilLevel: String(this.form.defaultLateEntryUntilLevel),
          defaultMaxReentries: String(this.form.defaultMaxReentries),
          defaultRebuyUntilLevel: String(this.form.defaultRebuyUntilLevel),
          defaultAddonUntilLevel: String(this.form.defaultAddonUntilLevel)
        };
      },
      validate: function () {
        if (!this.form.clubName || !this.form.clubName.trim()) return '请填写俱乐部名称';
        if (!this.form.currencySymbol || !this.form.currencySymbol.trim()) return '请填写货币符号';
        if (this.form.currencySymbol.trim().length > 4) return '货币符号最多 4 个字符';
        var publicBaseUrl = (this.form.publicBaseUrl || '').trim();
        if (publicBaseUrl && !/^https?:\/\/[^\s/]+(\/[^\s]*)?$/i.test(publicBaseUrl)) {
          return '对外访问地址需以 http:// 或 https:// 开头，例如 http://192.168.1.20:8080';
        }
        if (this.form.defaultStartingStack < 1) return '默认起始筹码必须大于 0';
        if (this.form.defaultTableCount < 1) return '默认桌数至少为 1';
        if (this.form.defaultSeatsPerTable < 2) return '每桌座位至少为 2';
        return '';
      },
      save: function () {
        var self = this;
        if (this.saving) return;
        var error = this.validate();
        if (error) {
          this.$message.warning(error);
          return;
        }
        this.saving = true;
        PokerApi.put('/api/settings', { settings: this.buildPayload() }).then(function (data) {
          self.$message.success('设置已保存');
          if (data) {
            self.applySettings(data);
            EventBus.$emit('settings:changed', data);
          }
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.saving = false;
        });
      },
      downloadBackup: function () {
        var self = this;
        if (this.backupLoading) return;
        this.backupLoading = true;
        PokerApi.download('/api/backup/database').then(function (file) {
          Poker.downloadBlob(file.blob, file.filename || 'pokerclock-backup.db');
          self.$message.success('数据库备份已开始下载');
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.backupLoading = false;
        });
      }
    },
    template: [
      '<div class="page">',
      '  <div class="page-toolbar">',
      '    <div class="toolbar-left">',
      '      <span class="page-title-inline">系统设置</span>',
      '      <span class="muted small">这些默认值会用于新建赛事的初始表单</span>',
      '    </div>',
      '    <div class="toolbar-right">',
      '      <el-button icon="el-icon-refresh" @click="loadAll" :disabled="saving">重新加载</el-button>',
      '      <el-button type="primary" icon="el-icon-check" :loading="saving" @click="save">保存设置</el-button>',
      '    </div>',
      '  </div>',
      '',
      '  <div v-loading="loading">',
      '    <div class="panel">',
      '      <div class="panel-header">',
      '        <div class="panel-title">俱乐部信息</div>',
      '        <span class="muted small">将展示在大屏与登录页</span>',
      '      </div>',
      '      <el-form label-width="110px" size="small" class="settings-form">',
      '        <div class="form-grid-2">',
      '          <el-form-item label="俱乐部名称">',
      '            <el-input v-model="form.clubName" maxlength="50" placeholder="例如：PokerClock 俱乐部"></el-input>',
      '          </el-form-item>',
      '          <el-form-item label="货币符号">',
      '            <el-input v-model="form.currencySymbol" maxlength="4" style="width:120px" placeholder="¥"></el-input>',
      '            <span class="muted small ml-8">金额显示为 {{ form.currencySymbol }}1,000.00</span>',
      '          </el-form-item>',
      '        </div>',
      '        <el-form-item label="对外访问地址">',
      '          <el-input v-model="form.publicBaseUrl" maxlength="200" placeholder="例如：http://192.168.1.20:8080" style="max-width:420px"></el-input>',
      '          <div class="muted small mt-4">用于生成报名、积分查询二维码。留空时自动使用当前访问地址或服务器局域网 IP；门店对外网访问时可填写域名。</div>',
      '        </el-form-item>',
      '      </el-form>',
      '    </div>',
      '',
      '    <div class="panel">',
      '      <div class="panel-header">',
      '        <div class="panel-title">默认赛事参数</div>',
      '        <span class="muted small">单次报名合计 {{ fmtMoney(entryTotalCents, form.currencySymbol) }}</span>',
      '      </div>',
      '      <el-form label-width="150px" size="small" class="settings-form">',
      '        <div class="section-title">买入与奖金</div>',
      '        <div class="form-grid-3">',
      '          <el-form-item label="默认买入（元）">',
      '            <el-input-number v-model="form.defaultBuyInYuan" :min="0" :precision="2" :step="50" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '          <el-form-item label="默认服务费（元）">',
      '            <el-input-number v-model="form.defaultFeeYuan" :min="0" :precision="2" :step="10" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '          <el-form-item label="默认赏金（元）">',
      '            <el-input-number v-model="form.defaultBountyYuan" :min="0" :precision="2" :step="10" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '          <el-form-item label="默认 Add-on（元）">',
      '            <el-input-number v-model="form.defaultAddOnYuan" :min="0" :precision="2" :step="10" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '          <el-form-item label="Add-on 筹码">',
      '            <el-input-number v-model="form.defaultAddOnChips" :min="0" :step="1000" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '          <el-form-item label="起始筹码">',
      '            <el-input-number v-model="form.defaultStartingStack" :min="1" :step="1000" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '        </div>',
      '        <div class="section-title">桌面与报名规则</div>',
      '        <div class="form-grid-3">',
      '          <el-form-item label="默认桌数">',
      '            <el-input-number v-model="form.defaultTableCount" :min="1" :max="50" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '          <el-form-item label="每桌座位">',
      '            <el-input-number v-model="form.defaultSeatsPerTable" :min="2" :max="10" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '          <el-form-item label="迟到报名截止级别">',
      '            <el-input-number v-model="form.defaultLateEntryUntilLevel" :min="0" :max="999" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '          <el-form-item label="最多再报名次数">',
      '            <el-input-number v-model="form.defaultMaxReentries" :min="0" :max="99" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '          <el-form-item label="重买截止级别">',
      '            <el-input-number v-model="form.defaultRebuyUntilLevel" :min="0" :max="999" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '          <el-form-item label="Add-on 截止级别">',
      '            <el-input-number v-model="form.defaultAddonUntilLevel" :min="0" :max="999" controls-position="right" style="width:100%"></el-input-number>',
      '          </el-form-item>',
      '        </div>',
      '        <div class="muted small">截止级别为 0 表示不限制；新建赛事后仍可单独调整每场参数。</div>',
      '      </el-form>',
      '    </div>',
      '',
      '    <div class="panel">',
      '      <div class="panel-header">',
      '        <div class="panel-title">数据备份</div>',
      '        <span class="muted small">SQLite 单文件数据库</span>',
      '      </div>',
      '      <div class="settings-backup">',
      '        <div>',
      '          <div class="strong">下载数据库快照</div>',
      '          <div class="muted small mt-4">使用 VACUUM INTO 生成一致性副本，可在赛事间隙备份，不影响正在进行的计时。</div>',
      '        </div>',
      '        <el-button type="primary" icon="el-icon-download" :loading="backupLoading" @click="downloadBackup">下载备份</el-button>',
      '      </div>',
      '      <div class="divider-soft"></div>',
      '      <div class="muted small">',
      '        恢复备份：停止服务后，用备份文件替换 data/pokerclock.db（同时删除 .db-wal / .db-shm），再重新启动。',
      '      </div>',
      '    </div>',
      '',
      '    <div class="panel">',
      '      <div class="panel-header">',
      '        <div class="panel-title">安全提示</div>',
      '      </div>',
      '      <div class="muted small">',
      '        管理口令默认为 poker123，建议通过环境变量 POKERCLOCK_ADMIN_PASSWORD 覆盖后重启服务。',
      '        管理员令牌保存在浏览器会话中，关闭标签页后需要重新登录。',
      '      </div>',
      '    </div>',
      '  </div>',
      '</div>'
    ].join('')
  };
})();
