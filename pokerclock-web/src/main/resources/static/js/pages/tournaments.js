/* 赛事列表与创建 */
(function () {
  window.PokerPages = window.PokerPages || {};

  function emptyForm() {
    return {
      name: '',
      structureId: null,
      payoutTemplateId: null,
      buyInYuan: 100,
      feeYuan: 0,
      bountyYuan: 0,
      addOnYuan: 50,
      addOnChips: 5000,
      startingStack: 10000,
      tableCount: 2,
      seatsPerTable: 9,
      lateEntryUntilLevel: 6,
      maxReentries: 2,
      rebuyUntilLevel: 8,
      addonUntilLevel: 6,
      currencySymbol: '¥',
      note: ''
    };
  }

  window.PokerPages.Tournaments = {
    name: 'TournamentsPage',
    mixins: [Poker.uiMixin, Poker.adminPageMixin],
    data: function () {
      return {
        loading: false,
        list: [],
        keyword: '',
        statusFilter: '',
        createVisible: false,
        submitting: false,
        structures: [],
        payoutTemplates: [],
        settings: {},
        form: emptyForm(),
        rules: {
          name: [{ required: true, message: '请输入赛事名称', trigger: 'blur' }],
          structureId: [{ required: true, message: '请选择盲注模板', trigger: 'change' }],
          startingStack: [{ required: true, message: '请输入起始筹码', trigger: 'blur' }],
          buyInYuan: [{ required: true, message: '请输入买入金额', trigger: 'blur' }]
        }
      };
    },
    computed: {
      filteredList: function () {
        var keyword = (this.keyword || '').trim().toLowerCase();
        var status = this.statusFilter;
        return this.list.filter(function (item) {
          if (status && item.status !== status) return false;
          if (keyword && String(item.name || '').toLowerCase().indexOf(keyword) < 0) return false;
          return true;
        });
      },
      totalPrize: function () {
        return this.list.reduce(function (sum, item) {
          return sum + (item.prizePoolCents || 0);
        }, 0);
      },
      runningCount: function () {
        return this.list.filter(function (item) { return item.status === 'RUNNING'; }).length;
      },
      finishedCount: function () {
        return this.list.filter(function (item) { return item.status === 'FINISHED'; }).length;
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
        Promise.all([
          PokerApi.get('/api/tournaments'),
          PokerApi.get('/api/structures'),
          PokerApi.get('/api/payout-templates'),
          PokerApi.get('/api/settings')
        ]).then(function (results) {
          self.list = results[0] || [];
          self.structures = results[1] || [];
          self.payoutTemplates = results[2] || [];
          self.settings = results[3] || {};
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.loading = false;
        });
      },
      loadList: function () {
        var self = this;
        this.loading = true;
        PokerApi.get('/api/tournaments').then(function (data) {
          self.list = data || [];
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.loading = false;
        });
      },
      defaultName: function () {
        return '俱乐部赛事 ' + Poker.fmtDate(Date.now());
      },
      openCreate: function () {
        var self = this;
        var proceed = function () {
          var s = self.settings || {};
          var form = emptyForm();
          form.name = self.defaultName();
          form.structureId = self.structures.length ? self.structures[0].structure.id : null;
          form.payoutTemplateId = self.payoutTemplates.length ? self.payoutTemplates[0].template.id : null;
          form.buyInYuan = Poker.centsToYuan(Number(s.defaultBuyInCents || 10000));
          form.feeYuan = Poker.centsToYuan(Number(s.defaultFeeCents || 0));
          form.bountyYuan = Poker.centsToYuan(Number(s.defaultBountyCents || 0));
          form.addOnYuan = Poker.centsToYuan(Number(s.defaultAddOnCents || 5000));
          form.addOnChips = Number(s.defaultAddOnChips || 5000);
          form.startingStack = Number(s.defaultStartingStack || 10000);
          form.tableCount = Number(s.defaultTableCount || 2);
          form.seatsPerTable = Number(s.defaultSeatsPerTable || 9);
          form.lateEntryUntilLevel = Number(s.defaultLateEntryUntilLevel || 6);
          form.maxReentries = Number(s.defaultMaxReentries || 2);
          form.rebuyUntilLevel = Number(s.defaultRebuyUntilLevel || 8);
          form.addonUntilLevel = Number(s.defaultAddonUntilLevel || 6);
          form.currencySymbol = s.currencySymbol || self.$root.currencySymbol || '¥';
          self.form = form;
          self.createVisible = true;
          self.$nextTick(function () {
            if (self.$refs.createForm) self.$refs.createForm.clearValidate();
          });
        };
        if (!this.structures.length || !this.payoutTemplates.length) {
          PokerApi.get('/api/structures').then(function (structures) {
            self.structures = structures || [];
            return PokerApi.get('/api/payout-templates');
          }).then(function (templates) {
            self.payoutTemplates = templates || [];
            proceed();
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          });
        } else {
          proceed();
        }
      },
      submit: function () {
        var self = this;
        this.$refs.createForm.validate(function (valid) {
          if (!valid) return;
          var form = self.form;
          var payload = {
            name: form.name.trim(),
            structureId: form.structureId,
            payoutTemplateId: form.payoutTemplateId || null,
            buyInCents: Poker.parseMoneyToCents(form.buyInYuan),
            feeCents: Poker.parseMoneyToCents(form.feeYuan),
            bountyCents: Poker.parseMoneyToCents(form.bountyYuan),
            addOnCents: Poker.parseMoneyToCents(form.addOnYuan),
            addOnChips: Number(form.addOnChips || 0),
            startingStack: Number(form.startingStack || 0),
            tableCount: Number(form.tableCount || 1),
            seatsPerTable: Number(form.seatsPerTable || 9),
            lateEntryUntilLevel: Number(form.lateEntryUntilLevel || 1),
            maxReentries: Number(form.maxReentries || 0),
            rebuyUntilLevel: Number(form.rebuyUntilLevel || 1),
            addonUntilLevel: Number(form.addonUntilLevel || 1),
            currencySymbol: form.currencySymbol || '¥',
            note: form.note
          };
          self.submitting = true;
          PokerApi.post('/api/tournaments', payload).then(function (detail) {
            self.$message.success('赛事已创建，级别已从模板复制');
            self.createVisible = false;
            self.loadList();
            self.$router.push('/tournaments/' + detail.tournament.id).catch(function () { });
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          }).finally(function () {
            self.submitting = false;
          });
        });
      },
      deleteTournament: function (row) {
        var self = this;
        this.$confirm('确定删除赛事「' + row.name + '」？只有草稿且无报名记录的赛事可以删除。', '删除赛事', {
          type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
        }).then(function () {
          PokerApi.del('/api/tournaments/' + row.id).then(function () {
            self.$message.success('赛事已删除');
            self.loadList();
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          });
        }).catch(function () { });
      },
      goDetail: function (row) {
        this.$router.push('/tournaments/' + row.id).catch(function () { });
      },
      viewScreen: function (row) {
        this.$router.push('/clock/' + row.id).catch(function () { });
      },
      structureName: function (row) {
        for (var i = 0; i < this.structures.length; i++) {
          if (this.structures[i].structure.id === row.structureId) {
            return this.structures[i].structure.name;
          }
        }
        return '';
      }
    },
    template: [
      '<div class="page">',
      '  <div class="grid-stats mb-12">',
      '    <div class="stat-card"><div class="stat-label">全部赛事</div><div class="stat-value">{{ list.length }}</div><div class="stat-sub">历史累计</div></div>',
      '    <div class="stat-card"><div class="stat-label">进行中</div><div class="stat-value green">{{ runningCount }}</div><div class="stat-sub">进行中的赛事</div></div>',
      '    <div class="stat-card"><div class="stat-label">已结束</div><div class="stat-value">{{ finishedCount }}</div><div class="stat-sub">完赛记录</div></div>',
      '    <div class="stat-card"><div class="stat-label">累计奖池</div><div class="stat-value gold">{{ fmtMoney(totalPrize, $root.currencySymbol) }}</div><div class="stat-sub">全部赛事</div></div>',
      '  </div>',
      '',
      '  <div class="panel">',
      '    <div class="page-toolbar">',
      '      <div class="toolbar-left">',
      '        <el-input v-model="keyword" class="filter-input" prefix-icon="el-icon-search" placeholder="搜索赛事名称" clearable></el-input>',
      '        <el-select v-model="statusFilter" class="status-select" placeholder="全部状态" clearable>',
      '          <el-option label="草稿" value="DRAFT"></el-option>',
      '          <el-option label="进行中" value="RUNNING"></el-option>',
      '          <el-option label="已结束" value="FINISHED"></el-option>',
      '          <el-option label="已取消" value="CANCELLED"></el-option>',
      '        </el-select>',
      '        <el-button icon="el-icon-refresh" @click="loadList">刷新</el-button>',
      '      </div>',
      '      <div class="toolbar-right">',
      '        <el-button type="primary" icon="el-icon-plus" @click="openCreate">新建赛事</el-button>',
      '      </div>',
      '    </div>',
      '    <el-table :data="filteredList" v-loading="loading" stripe size="medium" empty-text="暂无赛事">',
      '      <el-table-column label="赛事" min-width="230">',
      '        <template slot-scope="scope">',
      '          <div class="tournament-name-cell">',
      '            <span class="name"><a href="javascript:void(0)" @click="goDetail(scope.row)">{{ scope.row.name }}</a></span>',
      '            <span class="sub">{{ fmtDateTime(scope.row.createdAt) }} 创建</span>',
      '          </div>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="状态" width="110">',
      '        <template slot-scope="scope">',
      '          <el-tag :type="statusType(scope.row.status)" size="small" effect="dark">{{ statusText(scope.row.status) }}</el-tag>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="当前级别" width="130">',
      '        <template slot-scope="scope">',
      '          <span v-if="scope.row.currentLevelLabel">{{ scope.row.currentLevelLabel }}</span>',
      '          <span v-else class="muted">--</span>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="人数" width="100">',
      '        <template slot-scope="scope">',
      '          <span class="mono">{{ scope.row.entriesTotal || 0 }}</span>',
      '          <span class="muted"> / 在场 {{ scope.row.playersActive || 0 }}</span>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="奖池" width="120">',
      '        <template slot-scope="scope"><span class="text-gold mono">{{ fmtMoney(scope.row.prizePoolCents, scope.row.currencySymbol) }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="买入" width="110">',
      '        <template slot-scope="scope"><span class="mono">{{ fmtMoney(scope.row.buyInCents, scope.row.currencySymbol) }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="开始时间" width="150">',
      '        <template slot-scope="scope">',
      '          <span v-if="scope.row.startTime">{{ fmtDateTime(scope.row.startTime) }}</span>',
      '          <span v-else class="muted">未开始</span>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="操作" width="210" fixed="right">',
      '        <template slot-scope="scope">',
      '          <div class="row-actions">',
      '            <el-button type="text" size="small" @click="goDetail(scope.row)">详情</el-button>',
      '            <el-button type="text" size="small" @click="viewScreen(scope.row)">大屏</el-button>',
      '            <el-button v-if="scope.row.status === \'DRAFT\'" type="text" size="small" class="text-red" @click="deleteTournament(scope.row)">删除</el-button>',
      '          </div>',
      '        </template>',
      '      </el-table-column>',
      '    </el-table>',
      '  </div>',
      '',
      '  <el-dialog title="新建赛事" :visible.sync="createVisible" width="780px" append-to-body :close-on-click-modal="false">',
      '    <el-form ref="createForm" :model="form" :rules="rules" label-width="108px" size="small">',
      '      <el-form-item label="赛事名称" prop="name">',
      '        <el-input v-model="form.name" maxlength="60" show-word-limit placeholder="例如：周六会员赛"></el-input>',
      '      </el-form-item>',
      '      <div class="form-grid">',
      '        <el-form-item label="盲注模板" prop="structureId">',
      '          <el-select v-model="form.structureId" placeholder="选择盲注模板" style="width:100%">',
      '            <el-option v-for="item in structures" :key="item.structure.id" :label="item.structure.name" :value="item.structure.id"></el-option>',
      '          </el-select>',
      '        </el-form-item>',
      '        <el-form-item label="奖励模板">',
      '          <el-select v-model="form.payoutTemplateId" placeholder="默认按奖池分配" clearable style="width:100%">',
      '            <el-option v-for="item in payoutTemplates" :key="item.template.id" :label="item.template.name" :value="item.template.id"></el-option>',
      '          </el-select>',
      '        </el-form-item>',
      '        <el-form-item label="买入金额" prop="buyInYuan">',
      '          <el-input-number v-model="form.buyInYuan" :min="0" :precision="2" :step="10" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="服务费">',
      '          <el-input-number v-model="form.feeYuan" :min="0" :precision="2" :step="5" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="赏金">',
      '          <el-input-number v-model="form.bountyYuan" :min="0" :precision="2" :step="5" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="Add-on 价格">',
      '          <el-input-number v-model="form.addOnYuan" :min="0" :precision="2" :step="10" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="起始筹码" prop="startingStack">',
      '          <el-input-number v-model="form.startingStack" :min="1" :step="1000" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="Add-on 筹码">',
      '          <el-input-number v-model="form.addOnChips" :min="0" :step="1000" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="桌数">',
      '          <el-input-number v-model="form.tableCount" :min="1" :max="20" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="每桌座位">',
      '          <el-input-number v-model="form.seatsPerTable" :min="2" :max="10" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="迟到报名至">',
      '          <el-input-number v-model="form.lateEntryUntilLevel" :min="1" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="最大再报名">',
      '          <el-input-number v-model="form.maxReentries" :min="0" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="重买截止级">',
      '          <el-input-number v-model="form.rebuyUntilLevel" :min="1" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="Add-on 截止级">',
      '          <el-input-number v-model="form.addonUntilLevel" :min="1" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="货币符号">',
      '          <el-input v-model="form.currencySymbol" maxlength="3"></el-input>',
      '        </el-form-item>',
      '      </div>',
      '      <el-form-item label="备注">',
      '        <el-input v-model="form.note" type="textarea" :rows="2" maxlength="200" show-word-limit></el-input>',
      '      </el-form-item>',
      '      <el-alert type="info" :closable="false" show-icon',
      '        title="赛事创建后会复制盲注模板作为独立副本，后续修改模板不会影响本赛事。"></el-alert>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="createVisible = false">取消</el-button>',
      '      <el-button type="primary" :loading="submitting" @click="submit">创建赛事</el-button>',
      '    </span>',
      '  </el-dialog>',
      '</div>'
    ].join('')
  };
})();
