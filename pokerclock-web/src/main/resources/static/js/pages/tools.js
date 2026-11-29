/* 扑克工具箱：胜率、边池、ICM / Chip Chop、牌型速查 */
(function () {
  window.PokerPages = window.PokerPages || {};

  function newVillain(index) {
    return { name: '对手 ' + index, cards: [] };
  }

  window.PokerPages.Tools = {
    name: 'ToolsPage',
    mixins: [Poker.uiMixin],
    data: function () {
      return {
        activeTab: 'odds',
        /* 胜率 */
        heroCards: [],
        boardCards: [],
        deadCards: [],
        villains: [newVillain(1)],
        iterations: 10000,
        oddsLoading: false,
        oddsResult: null,
        pickerVisible: false,
        pickerTarget: '',
        pickerTitle: '选择牌面',
        pickerValue: [],
        pickerMax: 2,
        /* 边池 */
        sidePlayers: [
          { name: '玩家 1', contribution: 1000, folded: false },
          { name: '玩家 2', contribution: 2000, folded: false },
          { name: '玩家 3', contribution: 2000, folded: false }
        ],
        sideLoading: false,
        sideResult: null,
        /* ICM */
        icmPlayers: [
          { name: '玩家 1', stack: 6000 },
          { name: '玩家 2', stack: 4000 },
          { name: '玩家 3', stack: 3000 },
          { name: '玩家 4', stack: 2000 }
        ],
        icmPayouts: [500, 300, 200],
        icmLoading: false,
        icmResult: null,
        /* 牌型 */
        handRanks: [
          { name: '皇家同花顺', desc: 'A、K、Q、J、10 同一花色', cards: ['As', 'Ks', 'Qs', 'Js', 'Ts'] },
          { name: '同花顺', desc: '五张连续且同花', cards: ['9h', '8h', '7h', '6h', '5h'] },
          { name: '四条', desc: '四张同点数 + 一张踢脚', cards: ['Ac', 'Ad', 'Ah', 'As', 'Kd'] },
          { name: '葫芦', desc: '三条 + 一对', cards: ['Kc', 'Kd', 'Kh', '9s', '9d'] },
          { name: '同花', desc: '五张同花色，不连续', cards: ['Ah', 'Jh', '8h', '5h', '2h'] },
          { name: '顺子', desc: '五张连续，不同花色', cards: ['9c', '8d', '7s', '6h', '5c'] },
          { name: '三条', desc: '三张同点数', cards: ['Qc', 'Qd', 'Qh', '7s', '4d'] },
          { name: '两对', desc: '两个不同的对子', cards: ['Js', 'Jd', '8c', '8h', '3s'] },
          { name: '一对', desc: '两张同点数', cards: ['Tc', 'Td', 'As', '7h', '3c'] },
          { name: '高牌', desc: '以上皆无，比较最大单牌', cards: ['As', 'Qd', '9c', '6h', '3s'] }
        ]
      };
    },
    computed: {
      pickerExclude: function () {
        var all = [];
        var add = function (cards) {
          (cards || []).forEach(function (card) { if (card) all.push(card); });
        };
        add(this.heroCards);
        add(this.boardCards);
        add(this.deadCards);
        this.villains.forEach(function (villain) { add(villain.cards); });
        var current = this.pickerTarget ? this.targetCardArray(this.pickerTarget) : [];
        return all.filter(function (card) { return current.indexOf(card) < 0; });
      },
      icmPayoutTotal: function () {
        var sum = 0;
        this.icmPayouts.forEach(function (value) { sum += Math.round(Number(value || 0) * 100); });
        return sum;
      }
    },
    methods: {
      targetCardArray: function (target) {
        if (target === 'hero') return this.heroCards;
        if (target === 'board') return this.boardCards;
        if (target === 'dead') return this.deadCards;
        if (target && target.charAt(0) === 'v') {
          var villain = this.villains[Number(target.substring(1))];
          return villain ? villain.cards : [];
        }
        return [];
      },
      slotCards: function (target) {
        var max = target === 'hero' || (target && target.charAt(0) === 'v') ? 2 : 5;
        var cards = this.targetCardArray(target).slice(0, max);
        while (cards.length < max) cards.push(null);
        return cards;
      },
      openPicker: function (target) {
        var titleMap = { hero: 'Hero 底牌', board: '公共牌', dead: '已知死牌' };
        this.pickerTarget = target;
        this.pickerMax = target === 'hero' || target.charAt(0) === 'v' ? 2 : 5;
        this.pickerTitle = titleMap[target] || ('对手底牌 ' + (Number(target.substring(1)) + 1));
        this.pickerValue = this.targetCardArray(target).slice();
        this.pickerVisible = true;
      },
      onCardsPicked: function (cards) {
        if (this.pickerTarget === 'hero') {
          this.heroCards = cards;
        } else if (this.pickerTarget === 'board') {
          this.boardCards = cards;
        } else if (this.pickerTarget === 'dead') {
          this.deadCards = cards;
        } else if (this.pickerTarget.charAt(0) === 'v') {
          var index = Number(this.pickerTarget.substring(1));
          if (this.villains[index]) this.villains[index].cards = cards;
        }
      },
      clearTarget: function (target) {
        if (target === 'hero') this.heroCards = [];
        else if (target === 'board') this.boardCards = [];
        else if (target === 'dead') this.deadCards = [];
        else if (target.charAt(0) === 'v') {
          var index = Number(target.substring(1));
          if (this.villains[index]) this.villains[index].cards = [];
        }
      },
      addVillain: function () {
        if (this.villains.length >= 9) {
          this.$message.warning('最多支持 9 名对手');
          return;
        }
        this.villains.push(newVillain(this.villains.length + 1));
      },
      removeVillain: function (index) {
        if (this.villains.length <= 1) return;
        this.villains.splice(index, 1);
      },
      resetOdds: function () {
        this.heroCards = [];
        this.boardCards = [];
        this.deadCards = [];
        this.villains = [newVillain(1)];
        this.oddsResult = null;
      },
      calculateOdds: function () {
        var self = this;
        if (this.oddsLoading) return;
        var names = ['Hero'];
        var villains = this.villains.map(function (villain, index) {
          names.push(villain.name && villain.name.trim() ? villain.name.trim() : '对手 ' + (index + 1));
          return villain.cards.slice();
        });
        var request = {
          names: names,
          hero: this.heroCards.slice(),
          villains: villains,
          board: this.boardCards.slice(),
          dead: this.deadCards.slice(),
          iterations: Number(this.iterations)
        };
        this.oddsLoading = true;
        PokerApi.post('/api/tools/odds', request).then(function (result) {
          self.oddsResult = result;
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.oddsLoading = false;
        });
      },
      addSidePlayer: function () {
        if (this.sidePlayers.length >= 10) {
          this.$message.warning('边池计算最多支持 10 名玩家');
          return;
        }
        this.sidePlayers.push({
          name: '玩家 ' + (this.sidePlayers.length + 1),
          contribution: 0,
          folded: false
        });
      },
      removeSidePlayer: function (index) {
        if (this.sidePlayers.length <= 1) return;
        this.sidePlayers.splice(index, 1);
      },
      calculateSidePots: function () {
        var self = this;
        var request = {
          players: this.sidePlayers.map(function (player) {
            return {
              name: player.name && player.name.trim() ? player.name.trim() : '玩家',
              contribution: Number(player.contribution || 0),
              folded: !!player.folded
            };
          })
        };
        this.sideLoading = true;
        PokerApi.post('/api/tools/side-pots', request).then(function (result) {
          self.sideResult = result;
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.sideLoading = false;
        });
      },
      addIcmPlayer: function () {
        if (this.icmPlayers.length >= 12) {
          this.$message.warning('ICM 计算最多支持 12 人');
          return;
        }
        this.icmPlayers.push({ name: '玩家 ' + (this.icmPlayers.length + 1), stack: 5000 });
      },
      removeIcmPlayer: function (index) {
        if (this.icmPlayers.length <= 2) return;
        this.icmPlayers.splice(index, 1);
      },
      addPayout: function () {
        if (this.icmPayouts.length >= 12) return;
        this.icmPayouts.push(0);
      },
      removePayout: function (index) {
        if (this.icmPayouts.length <= 1) return;
        this.icmPayouts.splice(index, 1);
      },
      calculateIcm: function () {
        var self = this;
        var names = [];
        var stacks = [];
        for (var i = 0; i < this.icmPlayers.length; i++) {
          var player = this.icmPlayers[i];
          names.push(player.name && player.name.trim() ? player.name.trim() : '玩家 ' + (i + 1));
          stacks.push(Number(player.stack || 0));
        }
        var payouts = this.icmPayouts.map(function (value) {
          return Poker.parseMoneyToCents(value);
        });
        this.icmLoading = true;
        PokerApi.post('/api/tools/icm', { names: names, stacks: stacks, payouts: payouts }).then(function (result) {
          self.icmResult = result;
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.icmLoading = false;
        });
      },
      payoutLabel: function (index) {
        return index === 0 ? '冠军' : index === 1 ? '亚军' : index === 2 ? '季军' : '第 ' + (index + 1) + ' 名';
      }
    },
    template: [
      '<div class="page">',
      '  <el-tabs v-model="activeTab" class="detail-tabs">',
      '    <el-tab-pane label="胜率计算" name="odds">',
      '      <div class="panel">',
      '        <div class="panel-header">',
      '          <div class="panel-title">德州扑克胜率 / 权益</div>',
      '          <span class="muted small">Monte Carlo 估算 · 1000 - 50000 次</span>',
      '        </div>',
      '        <div class="section-title">Hero 底牌</div>',
      '        <div class="card-slots mb-12">',
      '          <template v-for="(card, idx) in slotCards(\'hero\')">',
      '            <span v-if="card" :key="\'hc\' + idx" class="card-slot filled" @click="openPicker(\'hero\')"><poker-card :card="card"></poker-card></span>',
      '            <span v-else :key="\'he\' + idx" class="card-slot" @click="openPicker(\'hero\')">+</span>',
      '          </template>',
      '          <el-button type="text" @click="clearTarget(\'hero\')" v-if="heroCards.length">清空</el-button>',
      '        </div>',
      '        <div class="section-title">公共牌</div>',
      '        <div class="card-slots mb-12">',
      '          <template v-for="(card, idx) in slotCards(\'board\')">',
      '            <span v-if="card" :key="\'bc\' + idx" class="card-slot filled" @click="openPicker(\'board\')"><poker-card :card="card"></poker-card></span>',
      '            <span v-else :key="\'be\' + idx" class="card-slot" @click="openPicker(\'board\')">+</span>',
      '          </template>',
      '          <el-button type="text" @click="clearTarget(\'board\')" v-if="boardCards.length">清空</el-button>',
      '        </div>',
      '        <div class="section-title">已知死牌（可选）</div>',
      '        <div class="card-slots mb-12">',
      '          <template v-for="(card, idx) in slotCards(\'dead\')">',
      '            <span v-if="card" :key="\'dc\' + idx" class="card-slot filled" @click="openPicker(\'dead\')"><poker-card :card="card"></poker-card></span>',
      '            <span v-else :key="\'de\' + idx" class="card-slot" @click="openPicker(\'dead\')">+</span>',
      '          </template>',
      '          <el-button type="text" @click="clearTarget(\'dead\')" v-if="deadCards.length">清空</el-button>',
      '        </div>',
      '        <div class="section-title">对手底牌（留空则随机）</div>',
      '        <div class="player-tool-row" v-for="(villain, vi) in villains" :key="vi">',
      '          <el-input v-model="villain.name" class="name-input" maxlength="20"></el-input>',
      '          <div class="card-slots">',
      '            <template v-for="(card, idx) in slotCards(\'v\' + vi)">',
      '              <span v-if="card" :key="\'vc\' + vi + \'_\' + idx" class="card-slot filled" @click="openPicker(\'v\' + vi)"><poker-card :card="card" small></poker-card></span>',
      '              <span v-else :key="\'ve\' + vi + \'_\' + idx" class="card-slot" @click="openPicker(\'v\' + vi)">+</span>',
      '            </template>',
      '          </div>',
      '          <el-button type="text" @click="clearTarget(\'v\' + vi)">清空</el-button>',
      '          <el-button type="text" class="text-red" v-if="villains.length > 1" @click="removeVillain(vi)">移除</el-button>',
      '        </div>',
      '        <div class="flex gap-8 mt-12" style="flex-wrap:wrap">',
      '          <el-button size="small" icon="el-icon-plus" @click="addVillain">添加对手</el-button>',
      '          <el-select v-model="iterations" style="width:160px" size="small">',
      '            <el-option label="快速 · 5,000 次" :value="5000"></el-option>',
      '            <el-option label="标准 · 10,000 次" :value="10000"></el-option>',
      '            <el-option label="精确 · 20,000 次" :value="20000"></el-option>',
      '            <el-option label="高精度 · 50,000 次" :value="50000"></el-option>',
      '          </el-select>',
      '          <el-button type="primary" icon="el-icon-s-data" :loading="oddsLoading" @click="calculateOdds">计算胜率</el-button>',
      '          <el-button @click="resetOdds">重置</el-button>',
      '        </div>',
      '      </div>',
      '',
      '      <div class="panel" v-if="oddsResult">',
      '        <div class="panel-header">',
      '          <div class="panel-title">计算结果</div>',
      '          <span class="muted small">模拟 {{ fmtNumber(oddsResult.iterations) }} 次 · 耗时 {{ oddsResult.elapsedMs }} ms · 估算值</span>',
      '        </div>',
      '        <el-table :data="oddsResult.players" size="medium" stripe>',
      '          <el-table-column label="玩家" min-width="160">',
      '            <template slot-scope="scope">',
      '              <div class="flex gap-8">',
      '                <span>{{ scope.row.name }}</span>',
      '                <poker-card v-for="card in scope.row.cards" :key="card" :card="card" small></poker-card>',
      '              </div>',
      '            </template>',
      '          </el-table-column>',
      '          <el-table-column label="胜率" width="110" align="right">',
      '            <template slot-scope="scope"><span class="text-green strong">{{ scope.row.winPct }}%</span></template>',
      '          </el-table-column>',
      '          <el-table-column label="平局率" width="110" align="right">',
      '            <template slot-scope="scope">{{ scope.row.tiePct }}%</template>',
      '          </el-table-column>',
      '          <el-table-column label="权益" width="260">',
      '            <template slot-scope="scope">',
      '              <div class="flex gap-8">',
      '                <div class="odds-bar" style="flex:1"><span :style="{ width: Math.min(100, scope.row.equityPct) + \'%\' }"></span></div>',
      '                <span class="text-gold mono" style="width:64px;text-align:right">{{ scope.row.equityPct }}%</span>',
      '              </div>',
      '            </template>',
      '          </el-table-column>',
      '        </el-table>',
      '        <div class="muted small mt-12">权益 = 获胜 + 平局按人数均分，结果为 Monte Carlo 估算，仅供参考。</div>',
      '      </div>',
      '    </el-tab-pane>',
      '',
      '    <el-tab-pane label="边池计算" name="sidepot">',
      '      <div class="panel">',
      '        <div class="panel-header">',
      '          <div class="panel-title">边池拆分</div>',
      '          <span class="muted small">投入筹码按层划分，弃牌玩家仍贡献底池</span>',
      '        </div>',
      '        <div class="player-tool-row" v-for="(player, index) in sidePlayers" :key="index">',
      '          <el-input v-model="player.name" class="name-input" maxlength="20"></el-input>',
      '          <el-input-number v-model="player.contribution" :min="0" :step="100" class="num-input"></el-input-number>',
      '          <span class="muted small">筹码</span>',
      '          <el-switch v-model="player.folded" active-text="已弃牌" inactive-text="未弃牌"></el-switch>',
      '          <el-button type="text" class="text-red" v-if="sidePlayers.length > 1" @click="removeSidePlayer(index)">移除</el-button>',
      '        </div>',
      '        <div class="flex gap-8 mt-12" style="flex-wrap:wrap">',
      '          <el-button size="small" icon="el-icon-plus" @click="addSidePlayer">添加玩家</el-button>',
      '          <el-button type="primary" icon="el-icon-s-grid" :loading="sideLoading" @click="calculateSidePots">计算边池</el-button>',
      '        </div>',
      '      </div>',
      '      <div class="panel" v-if="sideResult">',
      '        <div class="panel-header">',
      '          <div class="panel-title">底池结构</div>',
      '          <span class="muted small">有效筹码合计 {{ fmtNumber(sideResult.total) }}</span>',
      '        </div>',
      '        <el-table :data="sideResult.pots" size="medium" stripe empty-text="没有形成底池">',
      '          <el-table-column prop="label" label="底池" width="120"></el-table-column>',
      '          <el-table-column label="金额" width="140" align="right">',
      '            <template slot-scope="scope"><span class="text-gold mono">{{ fmtNumber(scope.row.amount) }}</span></template>',
      '          </el-table-column>',
      '          <el-table-column label="有资格玩家">',
      '            <template slot-scope="scope">{{ scope.row.eligibleNames.join(\'、\') }}</template>',
      '          </el-table-column>',
      '        </el-table>',
      '        <div class="mt-12" v-if="sideResult.returned && sideResult.returned.length">',
      '          <el-alert type="info" :closable="false" show-icon title="以下无人跟注的筹码将退回玩家"></el-alert>',
      '          <div class="transfer-list mt-12">',
      '            <div class="transfer-item" v-for="(item, index) in sideResult.returned" :key="index">',
      '              <span>{{ item.playerName }}</span><span class="arrow">退回</span><span class="text-gold">{{ fmtNumber(item.amount) }}</span>',
      '            </div>',
      '          </div>',
      '        </div>',
      '      </div>',
      '    </el-tab-pane>',
      '',
      '    <el-tab-pane label="ICM / Chip Chop" name="icm">',
      '      <div class="panel">',
      '        <div class="panel-header">',
      '          <div class="panel-title">ICM 与筹码分配对比</div>',
      '          <span class="muted small">Malmuth-Harville 模型 · 最多 12 人</span>',
      '        </div>',
      '        <div class="section-title">选手筹码</div>',
      '        <div class="player-tool-row" v-for="(player, index) in icmPlayers" :key="index">',
      '          <el-input v-model="player.name" class="name-input" maxlength="20"></el-input>',
      '          <el-input-number v-model="player.stack" :min="1" :step="500" class="num-input"></el-input-number>',
      '          <span class="muted small">筹码</span>',
      '          <el-button type="text" class="text-red" v-if="icmPlayers.length > 2" @click="removeIcmPlayer(index)">移除</el-button>',
      '        </div>',
      '        <el-button size="small" icon="el-icon-plus" @click="addIcmPlayer">添加选手</el-button>',
      '        <div class="divider-soft"></div>',
      '        <div class="section-title">奖金结构（按名次，单位 {{ $root.currencySymbol }}）</div>',
      '        <div class="player-tool-row" v-for="(amount, index) in icmPayouts" :key="index">',
      '          <span class="text-gold" style="width:60px">{{ payoutLabel(index) }}</span>',
      '          <el-input-number v-model="icmPayouts[index]" :min="0" :precision="2" :step="50" class="num-input"></el-input-number>',
      '          <el-button type="text" class="text-red" v-if="icmPayouts.length > 1" @click="removePayout(index)">移除</el-button>',
      '        </div>',
      '        <div class="flex gap-8 mt-12" style="flex-wrap:wrap">',
      '          <el-button size="small" icon="el-icon-plus" @click="addPayout">添加名次</el-button>',
      '          <el-button type="primary" icon="el-icon-data-analysis" :loading="icmLoading" @click="calculateIcm">计算 ICM</el-button>',
      '          <span class="muted small">奖金总额 {{ fmtMoney(icmPayoutTotal, $root.currencySymbol) }}</span>',
      '        </div>',
      '      </div>',
      '      <div class="panel" v-if="icmResult">',
      '        <div class="panel-header">',
      '          <div class="panel-title">分配结果</div>',
      '          <span class="muted small">总奖金 {{ fmtMoney(icmResult.totalPrizeCents, $root.currencySymbol) }}</span>',
      '        </div>',
      '        <el-table :data="icmResult.rows" size="medium" stripe>',
      '          <el-table-column prop="name" label="选手" min-width="140"></el-table-column>',
      '          <el-table-column label="筹码" width="110" align="right">',
      '            <template slot-scope="scope">{{ fmtNumber(scope.row.stack) }}</template>',
      '          </el-table-column>',
      '          <el-table-column label="筹码占比" width="110" align="right">',
      '            <template slot-scope="scope">{{ scope.row.chipSharePct }}%</template>',
      '          </el-table-column>',
      '          <el-table-column label="ICM 金额" width="140" align="right">',
      '            <template slot-scope="scope"><span class="text-gold mono">{{ fmtMoney(scope.row.icmCents, $root.currencySymbol) }}</span></template>',
      '          </el-table-column>',
      '          <el-table-column label="ICM 占比" width="110" align="right">',
      '            <template slot-scope="scope">{{ scope.row.icmPct }}%</template>',
      '          </el-table-column>',
      '          <el-table-column label="Chip Chop" width="140" align="right">',
      '            <template slot-scope="scope"><span class="text-green mono">{{ fmtMoney(scope.row.chipChopCents, $root.currencySymbol) }}</span></template>',
      '          </el-table-column>',
      '        </el-table>',
      '        <div class="muted small mt-12">ICM 按筹码量推算获得各名次的概率；Chip Chop 直接按筹码比例分配。两者结果均为整数分，合计等于总奖金。</div>',
      '      </div>',
      '    </el-tab-pane>',
      '',
      '    <el-tab-pane label="牌型速查" name="ranks">',
      '      <div class="panel">',
      '        <div class="panel-header">',
      '          <div class="panel-title">德州扑克牌型大小</div>',
      '          <span class="muted small">从大到小排列</span>',
      '        </div>',
      '        <el-table :data="handRanks" size="medium" class="hand-rank-table">',
      '          <el-table-column label="#" width="60" align="center">',
      '            <template slot-scope="scope"><span class="text-gold">{{ scope.$index + 1 }}</span></template>',
      '          </el-table-column>',
      '          <el-table-column prop="name" label="牌型" width="140"></el-table-column>',
      '          <el-table-column label="示例" width="360">',
      '            <template slot-scope="scope">',
      '              <div class="hand-rank-cards">',
      '                <poker-card v-for="card in scope.row.cards" :key="card" :card="card" small></poker-card>',
      '              </div>',
      '            </template>',
      '          </el-table-column>',
      '          <el-table-column prop="desc" label="说明"></el-table-column>',
      '        </el-table>',
      '      </div>',
      '    </el-tab-pane>',
      '  </el-tabs>',
      '',
      '  <card-picker :visible.sync="pickerVisible" :value="pickerValue" :exclude="pickerExclude"',
      '    :max="pickerMax" :title="pickerTitle" @confirm="onCardsPicked"></card-picker>',
      '</div>'
    ].join('')
  };
})();
