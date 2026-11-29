/* 手机扫码自助报名：匿名提交，管理员审核后生成正式报名记录 */
(function () {
  window.PokerPages = window.PokerPages || {};

  window.PokerPages.PublicRegister = {
    name: 'PublicRegisterPage',
    mixins: [Poker.uiMixin],
    data: function () {
      return {
        id: null,
        loading: false,
        submitting: false,
        error: '',
        info: null,
        form: { name: '', phone: '', note: '' },
        success: false,
        submittedName: '',
        submittedPhone: ''
      };
    },
    computed: {
      currency: function () {
        return this.info && this.info.currencySymbol
          ? this.info.currencySymbol : (this.$root.currencySymbol || '¥');
      },
      totalCostCents: function () {
        if (!this.info) return 0;
        return (this.info.buyInCents || 0) + (this.info.feeCents || 0) + (this.info.bountyCents || 0);
      },
      maskedPhone: function () {
        var phone = String(this.submittedPhone || '');
        if (phone.length >= 7) {
          return phone.slice(0, 3) + '****' + phone.slice(-4);
        }
        return phone;
      }
    },
    created: function () {
      this.id = this.$route && this.$route.params.id ? Number(this.$route.params.id) : null;
    },
    mounted: function () {
      this.loadInfo();
    },
    methods: {
      loadInfo: function () {
        var self = this;
        if (!this.id) {
          this.error = '报名链接无效';
          return;
        }
        this.loading = true;
        this.error = '';
        PokerApi.public.registrationInfo(this.id).then(function (info) {
          self.info = info || null;
          if (!self.info) self.error = '赛事不存在';
        }).catch(function (error) {
          self.error = Poker.errorMessage(error);
        }).finally(function () {
          self.loading = false;
        });
      },
      submit: function () {
        var self = this;
        if (this.submitting) return;
        var name = String(this.form.name || '').trim();
        var phone = String(this.form.phone || '').trim();
        if (!name) {
          this.$message.warning('请输入姓名');
          return;
        }
        if (!phone) {
          this.$message.warning('请输入联系电话');
          return;
        }
        this.submitting = true;
        PokerApi.public.submitRegistration(this.id, {
          name: name,
          phone: phone,
          note: String(this.form.note || '').trim()
        }).then(function (result) {
          self.submittedName = name;
          self.submittedPhone = phone;
          self.success = true;
          self.$message.success(result && result.message ? result.message : '报名申请已提交');
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.submitting = false;
        });
      },
      submitAnother: function () {
        this.success = false;
        this.form = { name: '', phone: '', note: '' };
        this.loadInfo();
      },
      goScreen: function () {
        if (this.id) this.$router.push('/screen/' + this.id).catch(function () { });
      }
    },
    template: [
      '<div class="public-page public-register-page">',
      '  <div class="public-page-inner">',
      '    <div class="public-brand">',
      '      <div class="brand-mark">♠</div>',
      '      <div>',
      '        <div class="public-brand-name">{{ $root.clubName || "PokerClock 俱乐部" }}</div>',
      '        <div class="public-brand-sub">赛事自助报名</div>',
      '      </div>',
      '    </div>',
      '',
      '    <div class="public-card" v-loading="loading">',
      '      <div v-if="error" class="public-empty">',
      '        <div class="public-empty-icon">♠</div>',
      '        <div>{{ error }}</div>',
      '        <el-button size="small" type="primary" plain @click="loadInfo">重新加载</el-button>',
      '      </div>',
      '',
      '      <template v-else-if="success">',
      '        <div class="public-success">',
      '          <div class="public-success-icon">✓</div>',
      '          <div class="public-success-title">报名申请已提交</div>',
      '          <div class="public-success-text">',
      '            {{ submittedName }}（{{ maskedPhone }}），请等待管理员审核。',
      '          </div>',
      '          <div class="public-success-hint">审核通过后，您的报名才会正式生效。如需修改信息，请联系现场工作人员。</div>',
      '        </div>',
      '        <div class="public-actions">',
      '          <el-button type="primary" @click="goScreen">查看赛事大屏</el-button>',
      '          <el-button @click="submitAnother">再提交一位</el-button>',
      '        </div>',
      '      </template>',
      '',
      '      <template v-else-if="info">',
      '        <div class="public-event-head">',
      '          <el-tag size="mini" :type="info.registrationOpen ? \'success\' : \'info\'" effect="plain">',
      '            {{ info.registrationOpen ? "报名开放中" : "报名已关闭" }}',
      '          </el-tag>',
      '          <span class="public-event-status">{{ info.status === "DRAFT" ? "报名中" : statusText(info.status) }}</span>',
      '        </div>',
      '        <div class="public-event-title">{{ info.name }}</div>',
      '        <div class="public-event-meta">',
      '          <span>起始筹码 {{ fmtNumber(info.startingStack) }}</span>',
      '          <span>已有 {{ info.entriesTotal || 0 }} 人次报名</span>',
      '        </div>',
      '',
      '        <div class="public-cost-grid">',
      '          <div class="public-cost-item"><span>买入</span><strong>{{ fmtMoney(info.buyInCents, currency) }}</strong></div>',
      '          <div class="public-cost-item"><span>服务费</span><strong>{{ fmtMoney(info.feeCents, currency) }}</strong></div>',
      '          <div class="public-cost-item"><span>赏金</span><strong>{{ fmtMoney(info.bountyCents, currency) }}</strong></div>',
      '        </div>',
      '        <div class="public-total"><span>报名合计</span><strong>{{ fmtMoney(totalCostCents, currency) }}</strong></div>',
      '',
      '        <div v-if="!info.registrationOpen" class="public-closed">',
      '          <div class="public-closed-title">当前无法自助报名</div>',
      '          <div>{{ info.closedReason || "报名已关闭" }}</div>',
      '          <div class="public-closed-hint">如已到现场，请联系工作人员协助报名。</div>',
      '        </div>',
      '',
      '        <el-form v-else class="public-form" label-position="top" @submit.native.prevent>',
      '          <el-form-item label="姓名" required>',
      '            <el-input v-model="form.name" size="large" maxlength="50" placeholder="请输入您的姓名或昵称"></el-input>',
      '          </el-form-item>',
      '          <el-form-item label="联系电话" required>',
      '            <el-input v-model="form.phone" size="large" type="tel" maxlength="30" placeholder="请输入手机号码"></el-input>',
      '          </el-form-item>',
      '          <el-form-item label="备注（选填）">',
      '            <el-input v-model="form.note" size="large" type="textarea" :rows="2" maxlength="200" show-word-limit placeholder="例如：预计到达时间"></el-input>',
      '          </el-form-item>',
      '          <el-alert title="提交后由管理员审核，审核通过后报名才会生效。" type="info" :closable="false" show-icon></el-alert>',
      '          <el-button class="public-submit" type="primary" size="large" :loading="submitting" @click="submit">提交报名申请</el-button>',
      '        </el-form>',
      '      </template>',
      '    </div>',
      '',
      '    <div class="public-foot">PokerClock · 请在俱乐部局域网内打开本页</div>',
      '  </div>',
      '</div>'
    ].join('')
  };
})();
