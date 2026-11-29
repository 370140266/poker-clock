/* 模板中心：盲注结构编辑器 / 奖励模板编辑器 */
(function () {
  window.PokerPages = window.PokerPages || {};

  function defaultLevels() {
    var blinds = [[25, 50], [50, 100], [75, 150], [100, 200], [150, 300], [200, 400]];
    return blinds.map(function (pair, index) {
      return {
        isBreak: false,
        smallBlind: pair[0],
        bigBlind: pair[1],
        ante: 0,
        durationMinutes: 20,
        label: index === 0 ? '起始级别' : ''
      };
    });
  }

  window.PokerPages.Templates = {
    name: 'TemplatesPage',
    mixins: [Poker.uiMixin, Poker.adminPageMixin],
    data: function () {
      return {
        activeTab: 'structures',
        loading: false,
        structures: [],
        payoutTemplates: [],
        /* 盲注结构编辑 */
        structureDialog: false,
        structureEditing: null,
        structureForm: { name: '', description: '', levels: [] },
        structureSaving: false,
        /* 奖励模板编辑 */
        payoutDialog: false,
        payoutEditing: null,
        payoutForm: { name: '', description: '', items: [] },
        payoutSaving: false
      };
    },
    computed: {
      structureReadonly: function () {
        return !!(this.structureEditing && this.structureEditing.structure
          && this.structureEditing.structure.builtin);
      },
      structureDialogTitle: function () {
        if (this.structureReadonly) return '查看盲注结构（内置模板）';
        return this.structureEditing ? '编辑盲注结构' : '新建盲注结构';
      },
      payoutReadonly: function () {
        return !!(this.payoutEditing && this.payoutEditing.template
          && this.payoutEditing.template.builtin);
      },
      payoutDialogTitle: function () {
        if (this.payoutReadonly) return '查看奖励模板（内置模板）';
        return this.payoutEditing ? '编辑奖励模板' : '新建奖励模板';
      },
      payoutGroups: function () {
        var map = {};
        this.payoutForm.items.forEach(function (item) {
          var key = item.playerMin + '-' + item.playerMax;
          if (!map[key]) {
            map[key] = { key: key, min: Number(item.playerMin), max: Number(item.playerMax), sum: 0, count: 0 };
          }
          map[key].sum += Number(item.percentage || 0);
          map[key].count += 1;
        });
        return Object.keys(map).map(function (key) {
          var group = map[key];
          group.sum = Math.round(group.sum * 100) / 100;
          group.valid = Math.abs(group.sum - 100) < 0.01;
          return group;
        }).sort(function (a, b) { return a.min - b.min; });
      },
      payoutSumValid: function () {
        var valid = this.payoutGroups.length > 0;
        this.payoutGroups.forEach(function (group) {
          if (!group.valid) valid = false;
        });
        return valid;
      },
      structureTotalMinutes: function () {
        var sum = 0;
        this.structureForm.levels.forEach(function (level) {
          sum += Number(level.durationMinutes || 0);
        });
        return Math.round(sum * 10) / 10;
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
          PokerApi.get('/api/structures'),
          PokerApi.get('/api/payout-templates')
        ]).then(function (results) {
          self.structures = results[0] || [];
          self.payoutTemplates = results[1] || [];
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.loading = false;
        });
      },
      structureInfo: function (row) {
        return row.structure || {};
      },
      payoutInfo: function (row) {
        return row.template || {};
      },
      structureDuration: function (row) {
        var seconds = 0;
        (row.levels || []).forEach(function (level) { seconds += level.durationSeconds || 0; });
        return this.fmtDuration(seconds * 1000);
      },
      payoutRangeCount: function (row) {
        var keys = {};
        (row.items || []).forEach(function (item) { keys[item.playerMin + '-' + item.playerMax] = true; });
        return Object.keys(keys).length;
      },
      payoutRanges: function (row) {
        var keys = {};
        (row.items || []).forEach(function (item) { keys[item.playerMin + '-' + item.playerMax] = true; });
        return Object.keys(keys).sort(function (a, b) {
          return Number(a.split('-')[0]) - Number(b.split('-')[0]);
        }).join('、');
      },
      /* ---------------- 盲注结构 ---------------- */
      openStructureCreate: function () {
        this.structureEditing = null;
        this.structureForm = {
          name: '',
          description: '',
          levels: defaultLevels()
        };
        this.structureDialog = true;
      },
      openStructureEdit: function (row) {
        var self = this;
        PokerApi.get('/api/structures/' + row.structure.id).then(function (data) {
          self.structureEditing = data;
          self.structureForm = {
            name: data.structure.name,
            description: data.structure.description || '',
            levels: (data.levels || []).map(function (level) {
              return {
                isBreak: !!level.isBreak,
                smallBlind: level.smallBlind || 0,
                bigBlind: level.bigBlind || 0,
                ante: level.ante || 0,
                durationMinutes: Math.round((level.durationSeconds || 0) / 6) / 10,
                label: level.label || ''
              };
            })
          };
          self.structureDialog = true;
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        });
      },
      addStructureLevel: function () {
        var levels = this.structureForm.levels;
        var previous = levels.length ? levels[levels.length - 1] : null;
        var bigBlind = previous && !previous.isBreak ? Math.max(50, previous.bigBlind * 2) : 100;
        levels.push({
          isBreak: false,
          smallBlind: Math.round(bigBlind / 2),
          bigBlind: bigBlind,
          ante: previous && !previous.isBreak ? previous.ante : 0,
          durationMinutes: previous ? previous.durationMinutes : 20,
          label: ''
        });
      },
      addStructureBreak: function () {
        this.structureForm.levels.push({
          isBreak: true,
          smallBlind: 0,
          bigBlind: 0,
          ante: 0,
          durationMinutes: 10,
          label: '休息'
        });
      },
      moveLevel: function (index, delta) {
        var target = index + delta;
        var levels = this.structureForm.levels;
        if (target < 0 || target >= levels.length) return;
        var item = levels.splice(index, 1)[0];
        levels.splice(target, 0, item);
      },
      removeLevel: function (index) {
        if (this.structureForm.levels.length <= 1) {
          this.$message.warning('至少保留一个级别');
          return;
        }
        this.structureForm.levels.splice(index, 1);
      },
      saveStructure: function () {
        var self = this;
        if (this.structureSaving) return;
        var name = (this.structureForm.name || '').trim();
        if (!name) {
          this.$message.warning('请输入模板名称');
          return;
        }
        if (!this.structureForm.levels.length) {
          this.$message.warning('至少需要一个盲注级别');
          return;
        }
        for (var i = 0; i < this.structureForm.levels.length; i++) {
          var level = this.structureForm.levels[i];
          if (!level.durationMinutes || level.durationMinutes < 1 / 60) {
            this.$message.warning('第 ' + (i + 1) + ' 个级别时长至少 1 秒');
            return;
          }
          if (!level.isBreak && level.bigBlind <= 0) {
            this.$message.warning('第 ' + (i + 1) + ' 个级别的大盲必须大于 0');
            return;
          }
          if (!level.isBreak && level.smallBlind > level.bigBlind) {
            this.$message.warning('第 ' + (i + 1) + ' 个级别的小盲不能大于大盲');
            return;
          }
        }
        var request = {
          name: name,
          description: this.structureForm.description,
          levels: this.structureForm.levels.map(function (level) {
            return {
              isBreak: !!level.isBreak,
              smallBlind: level.isBreak ? 0 : Math.round(Number(level.smallBlind || 0)),
              bigBlind: level.isBreak ? 0 : Math.round(Number(level.bigBlind || 0)),
              ante: level.isBreak ? 0 : Math.round(Number(level.ante || 0)),
              durationSeconds: Math.max(1, Math.round(Number(level.durationMinutes) * 60)),
              label: level.label || ''
            };
          })
        };
        this.structureSaving = true;
        var promise = this.structureEditing
          ? PokerApi.put('/api/structures/' + this.structureEditing.structure.id, request)
          : PokerApi.post('/api/structures', request);
        promise.then(function () {
          self.$message.success(self.structureEditing ? '盲注结构已保存' : '盲注结构已创建');
          self.structureDialog = false;
          self.loadAll();
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.structureSaving = false;
        });
      },
      cloneStructure: function (row) {
        this.cloneTemplate('/api/structures/' + row.structure.id + '/clone', '盲注结构副本已创建');
      },
      removeStructure: function (row) {
        this.removeTemplate('/api/structures/' + row.structure.id, '确定删除盲注结构「' + row.structure.name + '」？');
      },
      /* ---------------- 奖励模板 ---------------- */
      openPayoutCreate: function () {
        this.payoutEditing = null;
        this.payoutForm = {
          name: '',
          description: '',
          items: [
            { playerMin: 2, playerMax: 2, rankNo: 1, percentage: 65 },
            { playerMin: 2, playerMax: 2, rankNo: 2, percentage: 35 },
            { playerMin: 3, playerMax: 9, rankNo: 1, percentage: 50 },
            { playerMin: 3, playerMax: 9, rankNo: 2, percentage: 30 },
            { playerMin: 3, playerMax: 9, rankNo: 3, percentage: 20 }
          ]
        };
        this.payoutDialog = true;
      },
      openPayoutEdit: function (row) {
        var self = this;
        PokerApi.get('/api/payout-templates/' + row.template.id).then(function (data) {
          self.payoutEditing = data;
          self.payoutForm = {
            name: data.template.name,
            description: data.template.description || '',
            items: (data.items || []).map(function (item) {
              return {
                playerMin: item.playerMin,
                playerMax: item.playerMax,
                rankNo: item.rankNo,
                percentage: Number(item.percentage)
              };
            })
          };
          self.payoutDialog = true;
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        });
      },
      addPayoutItem: function () {
        var items = this.payoutForm.items;
        var last = items.length ? items[items.length - 1] : { playerMin: 2, playerMax: 2, rankNo: 1 };
        items.push({
          playerMin: last.playerMin,
          playerMax: last.playerMax,
          rankNo: Number(last.rankNo) + 1,
          percentage: 0
        });
      },
      addPayoutRange: function () {
        var items = this.payoutForm.items;
        var max = 2;
        items.forEach(function (item) { max = Math.max(max, Number(item.playerMax || 0)); });
        var min = max + 1;
        items.push({ playerMin: min, playerMax: min + 7, rankNo: 1, percentage: 100 });
      },
      removePayoutItem: function (index) {
        this.payoutForm.items.splice(index, 1);
      },
      savePayout: function () {
        var self = this;
        if (this.payoutSaving) return;
        var name = (this.payoutForm.name || '').trim();
        if (!name) {
          this.$message.warning('请输入模板名称');
          return;
        }
        if (!this.payoutForm.items.length) {
          this.$message.warning('至少需要一条奖励配置');
          return;
        }
        if (!this.payoutSumValid) {
          this.$message.error('每个人数区间的奖励比例合计必须等于 100%');
          return;
        }
        var request = {
          name: name,
          description: this.payoutForm.description,
          items: this.payoutForm.items.map(function (item) {
            return {
              playerMin: Number(item.playerMin),
              playerMax: Number(item.playerMax),
              rankNo: Number(item.rankNo),
              percentage: Number(item.percentage)
            };
          })
        };
        this.payoutSaving = true;
        var promise = this.payoutEditing
          ? PokerApi.put('/api/payout-templates/' + this.payoutEditing.template.id, request)
          : PokerApi.post('/api/payout-templates', request);
        promise.then(function () {
          self.$message.success(self.payoutEditing ? '奖励模板已保存' : '奖励模板已创建');
          self.payoutDialog = false;
          self.loadAll();
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.payoutSaving = false;
        });
      },
      clonePayout: function (row) {
        this.cloneTemplate('/api/payout-templates/' + row.template.id + '/clone', '奖励模板副本已创建');
      },
      removePayout: function (row) {
        this.removeTemplate('/api/payout-templates/' + row.template.id, '确定删除奖励模板「' + row.template.name + '」？');
      },
      cloneTemplate: function (url, message) {
        var self = this;
        PokerApi.post(url).then(function () {
          self.$message.success(message);
          self.loadAll();
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        });
      },
      removeTemplate: function (url, message) {
        var self = this;
        this.$confirm(message, '删除模板', {
          type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
        }).then(function () {
          PokerApi.del(url).then(function () {
            self.$message.success('模板已删除');
            self.loadAll();
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          });
        }).catch(function () { });
      },
      levelPreview: function (row) {
        if (row.isBreak) return '休息';
        return row.smallBlind + ' / ' + row.bigBlind + (Number(row.ante) > 0 ? '（Ante ' + row.ante + '）' : '');
      },
      levelDuration: function (row) {
        var minutes = Number(row.durationMinutes || 0);
        return minutes >= 1 ? minutes + ' 分钟' : Math.round(minutes * 60) + ' 秒';
      }
    },
    template: [
      '<div class="page">',
      '  <div class="page-toolbar">',
      '    <div class="toolbar-left">',
      '      <span class="page-title-inline">模板中心</span>',
      '      <span class="muted small">创建赛事时会快照克隆，之后修改模板不影响已开始的赛事</span>',
      '    </div>',
      '    <div class="toolbar-right">',
      '      <el-button icon="el-icon-refresh" @click="loadAll">刷新</el-button>',
      '    </div>',
      '  </div>',
      '',
      '  <el-tabs v-model="activeTab" class="detail-tabs">',
      '    <el-tab-pane label="盲注结构" name="structures">',
      '      <div class="panel">',
      '        <div class="panel-header">',
      '          <div class="panel-title">盲注结构模板</div>',
      '          <el-button type="primary" size="small" icon="el-icon-plus" @click="openStructureCreate">新建结构</el-button>',
      '        </div>',
      '        <el-table :data="structures" v-loading="loading" stripe size="medium" empty-text="暂无盲注结构">',
      '          <el-table-column label="名称" min-width="220">',
      '            <template slot-scope="scope">',
      '              <div class="tournament-name-cell">',
      '                <span class="name">{{ structureInfo(scope.row).name }}</span>',
      '                <span class="sub">{{ structureInfo(scope.row).description || "无描述" }}</span>',
      '              </div>',
      '            </template>',
      '          </el-table-column>',
      '          <el-table-column label="级别" width="90" align="right">',
      '            <template slot-scope="scope">{{ (scope.row.levels || []).length }}</template>',
      '          </el-table-column>',
      '          <el-table-column label="总时长" width="120" align="right">',
      '            <template slot-scope="scope">{{ structureDuration(scope.row) }}</template>',
      '          </el-table-column>',
      '          <el-table-column label="来源" width="90" align="center">',
      '            <template slot-scope="scope">',
      '              <el-tag v-if="structureInfo(scope.row).builtin" size="mini" type="warning">内置</el-tag>',
      '              <el-tag v-else size="mini" type="success">自定义</el-tag>',
      '            </template>',
      '          </el-table-column>',
      '          <el-table-column label="操作" width="200" fixed="right">',
      '            <template slot-scope="scope">',
      '              <div class="row-actions">',
      '                <el-button type="text" size="small" @click="openStructureEdit(scope.row)">{{ structureInfo(scope.row).builtin ? "查看" : "编辑" }}</el-button>',
      '                <el-button type="text" size="small" @click="cloneStructure(scope.row)">克隆</el-button>',
      '                <el-button type="text" size="small" class="text-red" v-if="!structureInfo(scope.row).builtin" @click="removeStructure(scope.row)">删除</el-button>',
      '              </div>',
      '            </template>',
      '          </el-table-column>',
      '        </el-table>',
      '      </div>',
      '    </el-tab-pane>',
      '',
      '    <el-tab-pane label="奖励模板" name="payouts">',
      '      <div class="panel">',
      '        <div class="panel-header">',
      '          <div class="panel-title">奖励模板</div>',
      '          <el-button type="primary" size="small" icon="el-icon-plus" @click="openPayoutCreate">新建模板</el-button>',
      '        </div>',
      '        <el-table :data="payoutTemplates" v-loading="loading" stripe size="medium" empty-text="暂无奖励模板">',
      '          <el-table-column label="名称" min-width="220">',
      '            <template slot-scope="scope">',
      '              <div class="tournament-name-cell">',
      '                <span class="name">{{ payoutInfo(scope.row).name }}</span>',
      '                <span class="sub">{{ payoutInfo(scope.row).description || "无描述" }}</span>',
      '              </div>',
      '            </template>',
      '          </el-table-column>',
      '          <el-table-column label="人数区间" min-width="180">',
      '            <template slot-scope="scope"><span class="muted">{{ payoutRanges(scope.row) }}</span></template>',
      '          </el-table-column>',
      '          <el-table-column label="配置条数" width="100" align="right">',
      '            <template slot-scope="scope">{{ (scope.row.items || []).length }}</template>',
      '          </el-table-column>',
      '          <el-table-column label="来源" width="90" align="center">',
      '            <template slot-scope="scope">',
      '              <el-tag v-if="payoutInfo(scope.row).builtin" size="mini" type="warning">内置</el-tag>',
      '              <el-tag v-else size="mini" type="success">自定义</el-tag>',
      '            </template>',
      '          </el-table-column>',
      '          <el-table-column label="操作" width="200" fixed="right">',
      '            <template slot-scope="scope">',
      '              <div class="row-actions">',
      '                <el-button type="text" size="small" @click="openPayoutEdit(scope.row)">{{ payoutInfo(scope.row).builtin ? "查看" : "编辑" }}</el-button>',
      '                <el-button type="text" size="small" @click="clonePayout(scope.row)">克隆</el-button>',
      '                <el-button type="text" size="small" class="text-red" v-if="!payoutInfo(scope.row).builtin" @click="removePayout(scope.row)">删除</el-button>',
      '              </div>',
      '            </template>',
      '          </el-table-column>',
      '        </el-table>',
      '      </div>',
      '    </el-tab-pane>',
      '  </el-tabs>',
      '',
      '  <el-dialog :title="structureDialogTitle" :visible.sync="structureDialog" width="980px"',
      '    top="5vh" append-to-body :close-on-click-modal="false">',
      '    <el-form label-width="80px" size="small" :disabled="structureReadonly">',
      '      <div class="form-grid-2">',
      '        <el-form-item label="名称" required>',
      '          <el-input v-model="structureForm.name" maxlength="50" placeholder="例如：周六常规赛"></el-input>',
      '        </el-form-item>',
      '        <el-form-item label="说明">',
      '          <el-input v-model="structureForm.description" maxlength="100" placeholder="可选"></el-input>',
      '        </el-form-item>',
      '      </div>',
      '    </el-form>',
      '    <el-table :data="structureForm.levels" size="small" max-height="52vh" class="level-edit-table">',
      '      <el-table-column label="#" width="46" align="center">',
      '        <template slot-scope="scope"><span class="muted">{{ scope.$index + 1 }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="休息" width="66" align="center">',
      '        <template slot-scope="scope">',
      '          <el-switch v-model="scope.row.isBreak" :disabled="structureReadonly"></el-switch>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="小盲" width="112">',
      '        <template slot-scope="scope">',
      '          <el-input-number v-model="scope.row.smallBlind" :min="0" :step="25" :disabled="scope.row.isBreak || structureReadonly" controls-position="right"></el-input-number>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="大盲" width="112">',
      '        <template slot-scope="scope">',
      '          <el-input-number v-model="scope.row.bigBlind" :min="0" :step="50" :disabled="scope.row.isBreak || structureReadonly" controls-position="right"></el-input-number>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="Ante" width="112">',
      '        <template slot-scope="scope">',
      '          <el-input-number v-model="scope.row.ante" :min="0" :step="25" :disabled="scope.row.isBreak || structureReadonly" controls-position="right"></el-input-number>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="时长(分钟)" width="126">',
      '        <template slot-scope="scope">',
      '          <el-input-number v-model="scope.row.durationMinutes" :min="1" :step="1" :precision="0" :disabled="structureReadonly" controls-position="right"></el-input-number>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="标签" min-width="120">',
      '        <template slot-scope="scope">',
      '          <el-input v-model="scope.row.label" maxlength="30" placeholder="可选" :disabled="structureReadonly"></el-input>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="操作" width="132" align="center" v-if="!structureReadonly">',
      '        <template slot-scope="scope">',
      '          <el-button type="text" size="mini" icon="el-icon-arrow-up" @click="moveLevel(scope.$index, -1)" :disabled="scope.$index === 0"></el-button>',
      '          <el-button type="text" size="mini" icon="el-icon-arrow-down" @click="moveLevel(scope.$index, 1)" :disabled="scope.$index === structureForm.levels.length - 1"></el-button>',
      '          <el-button type="text" size="mini" class="text-red" icon="el-icon-delete" @click="removeLevel(scope.$index)"></el-button>',
      '        </template>',
      '      </el-table-column>',
      '    </el-table>',
      '    <div class="flex gap-8 mt-12" v-if="!structureReadonly">',
      '      <el-button size="small" icon="el-icon-plus" @click="addStructureLevel">添加级别</el-button>',
      '      <el-button size="small" icon="el-icon-coffee-cup" @click="addStructureBreak">添加休息</el-button>',
      '      <span class="muted small">总时长约 {{ structureTotalMinutes }} 分钟</span>',
      '    </div>',
      '    <span slot="footer">',
      '      <el-button @click="structureDialog = false">关闭</el-button>',
      '      <el-button v-if="structureReadonly && structureEditing" @click="cloneStructure(structureEditing); structureDialog = false">克隆为副本</el-button>',
      '      <el-button v-if="!structureReadonly" type="primary" :loading="structureSaving" @click="saveStructure">保存</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <el-dialog :title="payoutDialogTitle" :visible.sync="payoutDialog" width="820px"',
      '    top="5vh" append-to-body :close-on-click-modal="false">',
      '    <el-form label-width="80px" size="small" :disabled="payoutReadonly">',
      '      <div class="form-grid-2">',
      '        <el-form-item label="名称" required>',
      '          <el-input v-model="payoutForm.name" maxlength="50" placeholder="例如：常规奖励结构"></el-input>',
      '        </el-form-item>',
      '        <el-form-item label="说明">',
      '          <el-input v-model="payoutForm.description" maxlength="100" placeholder="可选"></el-input>',
      '        </el-form-item>',
      '      </div>',
      '    </el-form>',
      '    <div class="payout-groups mb-12" v-if="payoutGroups.length">',
      '      <span class="muted small">比例校验：</span>',
      '      <el-tag v-for="group in payoutGroups" :key="group.key" size="small" :type="group.valid ? \'success\' : \'danger\'" class="mr-8">',
      '        {{ group.min }}-{{ group.max }} 人：{{ group.sum }}%',
      '      </el-tag>',
      '    </div>',
      '    <el-table :data="payoutForm.items" size="small" max-height="50vh">',
      '      <el-table-column label="人数下限" width="130">',
      '        <template slot-scope="scope">',
      '          <el-input-number v-model="scope.row.playerMin" :min="2" :step="1" :disabled="payoutReadonly" controls-position="right"></el-input-number>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="人数上限" width="130">',
      '        <template slot-scope="scope">',
      '          <el-input-number v-model="scope.row.playerMax" :min="2" :step="1" :disabled="payoutReadonly" controls-position="right"></el-input-number>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="名次" width="110">',
      '        <template slot-scope="scope">',
      '          <el-input-number v-model="scope.row.rankNo" :min="1" :step="1" :disabled="payoutReadonly" controls-position="right"></el-input-number>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="比例 (%)" width="130">',
      '        <template slot-scope="scope">',
      '          <el-input-number v-model="scope.row.percentage" :min="0" :max="100" :precision="2" :step="5" :disabled="payoutReadonly" controls-position="right"></el-input-number>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="分配说明" min-width="150">',
      '        <template slot-scope="scope">',
      '          <span class="muted small">{{ scope.row.playerMin === scope.row.playerMax ? (scope.row.playerMin + " 人桌") : (scope.row.playerMin + "-" + scope.row.playerMax + " 人桌") }} · 第 {{ scope.row.rankNo }} 名</span>',
      '        </template>',
      '      </el-table-column>',
      '      <el-table-column label="操作" width="70" align="center" v-if="!payoutReadonly">',
      '        <template slot-scope="scope">',
      '          <el-button type="text" size="mini" class="text-red" icon="el-icon-delete" @click="removePayoutItem(scope.$index)"></el-button>',
      '        </template>',
      '      </el-table-column>',
      '    </el-table>',
      '    <div class="flex gap-8 mt-12" v-if="!payoutReadonly">',
      '      <el-button size="small" icon="el-icon-plus" @click="addPayoutItem">追加名次</el-button>',
      '      <el-button size="small" icon="el-icon-document-add" @click="addPayoutRange">新增人数区间</el-button>',
      '      <span class="muted small">同一个人数区间的名次比例合计必须为 100%，区间之间不能重叠</span>',
      '    </div>',
      '    <span slot="footer">',
      '      <el-button @click="payoutDialog = false">关闭</el-button>',
      '      <el-button v-if="payoutReadonly && payoutEditing" @click="clonePayout(payoutEditing); payoutDialog = false">克隆为副本</el-button>',
      '      <el-button v-if="!payoutReadonly" type="primary" :loading="payoutSaving" @click="savePayout">保存</el-button>',
      '    </span>',
      '  </el-dialog>',
      '</div>'
    ].join('')
  };
})();
