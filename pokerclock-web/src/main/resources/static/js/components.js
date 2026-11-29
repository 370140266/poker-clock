/* 通用组件：扑克牌、牌面选择器 */
(function () {
  Vue.component('poker-card', {
    props: {
      card: { type: String, default: '' },
      small: { type: Boolean, default: false }
    },
    computed: {
      rank: function () {
        if (!this.card || this.card.length < 2) return '?';
        var r = this.card.charAt(0).toUpperCase();
        return r === 'T' ? '10' : r;
      },
      suitCode: function () {
        return this.card && this.card.length >= 2 ? this.card.charAt(1).toLowerCase() : '';
      },
      suitSymbol: function () {
        return { s: '♠', h: '♥', d: '♦', c: '♣' }[this.suitCode] || '';
      },
      color: function () {
        return this.suitCode === 'h' || this.suitCode === 'd' ? 'red' : 'black';
      }
    },
    template: '<span class="poker-card" :class="[color, { small: small }]">'
      + '<span class="pc-rank">{{ rank }}</span><span class="pc-suit">{{ suitSymbol }}</span></span>'
  });

  var CardPicker = {
    name: 'CardPicker',
    props: {
      visible: { type: Boolean, default: false },
      value: { type: Array, default: function () { return []; } },
      exclude: { type: Array, default: function () { return []; } },
      max: { type: Number, default: 2 },
      title: { type: String, default: '选择牌面' }
    },
    data: function () {
      return {
        selected: [],
        ranks: Poker.cardRanks,
        suits: Poker.cardSuits
      };
    },
    computed: {
      dialogVisible: {
        get: function () { return this.visible; },
        set: function (value) { this.$emit('update:visible', value); }
      }
    },
    watch: {
      visible: function (value) {
        if (value) {
          this.selected = (this.value || []).slice(0, this.max);
        }
      }
    },
    methods: {
      code: function (rank, suit) {
        return rank + suit;
      },
      isSelected: function (code) {
        return this.selected.indexOf(code) >= 0;
      },
      isExcluded: function (code) {
        return !this.isSelected(code) && this.exclude.indexOf(code) >= 0;
      },
      toggle: function (code) {
        var index = this.selected.indexOf(code);
        if (index >= 0) {
          this.selected.splice(index, 1);
          return;
        }
        if (this.isExcluded(code)) {
          this.$message.warning('该牌已被其他位置使用');
          return;
        }
        if (this.selected.length >= this.max) {
          this.$message.warning('最多选择 ' + this.max + ' 张牌');
          return;
        }
        this.selected.push(code);
      },
      clear: function () {
        this.selected = [];
      },
      confirm: function () {
        this.$emit('confirm', this.selected.slice());
        this.dialogVisible = false;
      },
      suitSymbol: function (suit) {
        return suit.symbol;
      }
    },
    template: [
      '<el-dialog :title="title" :visible.sync="dialogVisible" width="820px" append-to-body',
      '  custom-class="card-picker-dialog" :close-on-click-modal="false">',
      '  <div class="card-picker-head">',
      '    <span>已选 <b class="text-gold">{{ selected.length }}</b> / {{ max }} 张</span>',
      '    <span class="card-picker-preview">',
      '      <poker-card v-for="card in selected" :key="card" :card="card"></poker-card>',
      '    </span>',
      '    <el-button type="text" @click="clear">清空</el-button>',
      '  </div>',
      '  <div class="card-grid">',
      '    <div class="card-suit-row" v-for="suit in suits" :key="suit.code">',
      '      <div class="card-suit-label" :class="suit.color">{{ suit.symbol }}</div>',
      '      <div class="card-cell-list">',
      '        <button type="button" class="card-cell" v-for="rank in ranks" :key="rank"',
      '          :class="[suit.color, { selected: isSelected(code(rank, suit.code)), disabled: isExcluded(code(rank, suit.code)) }]"',
      '          @click="toggle(code(rank, suit.code))">',
      '          <span class="card-cell-rank">{{ rank === \'T\' ? \'10\' : rank }}</span>',
      '          <span class="card-cell-suit">{{ suit.symbol }}</span>',
      '        </button>',
      '      </div>',
      '    </div>',
      '  </div>',
      '  <span slot="footer">',
      '    <el-button @click="dialogVisible = false">取消</el-button>',
      '    <el-button type="primary" @click="confirm">确定</el-button>',
      '  </span>',
      '</el-dialog>'
    ].join('')
  };

  Vue.component('card-picker', CardPicker);
})();
