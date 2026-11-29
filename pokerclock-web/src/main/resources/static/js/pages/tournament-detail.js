/* 赛事详情：计时控制、盲注、报名/记账、淘汰赏金、座位、奖励与结算 */
(function () {
  window.PokerPages = window.PokerPages || {};

  function newLevelFrom(previous, fallbackBlind) {
    var bigBlind = previous && !previous.isBreak
      ? Math.max(50, Number(previous.bigBlind || 0) * 2)
      : (fallbackBlind || 100);
    return {
      isBreak: false,
      smallBlind: Math.round(bigBlind / 2),
      bigBlind: bigBlind,
      ante: previous && !previous.isBreak ? Number(previous.ante || 0) : 0,
      durationMinutes: previous ? Number(previous.durationMinutes || 20) : 20,
      label: ''
    };
  }

  window.PokerPages.TournamentDetail = {
    name: 'TournamentDetailPage',
    mixins: [Poker.uiMixin, Poker.adminPageMixin],
    data: function () {
      return {
        id: null,
        loading: false,
        activeTab: 'overview',
        nowTick: Date.now(),
        tournament: {},
        structureName: '',
        payoutTemplateName: '',
        levels: [],
        entries: [],
        registrations: [],
        registrationsLoading: false,
        ledger: { players: [], transfers: [], entries: [] },
        knockouts: [],
        seating: { tables: [], unassigned: [] },
        projection: { rows: [] },
        events: [],
        clock: {},
        structures: [],
        payoutTemplates: [],
        players: [],
        /* 报名 */
        entryDialog: false,
        entrySaving: false,
        entryForm: { mode: 'new', playerId: null, name: '', phone: '', paid: true, note: '' },
        /* 自助报名审核与二维码 */
        joinDialog: false,
        joinUrl: '',
        joinQrError: '',
        approveDialog: false,
        approveSaving: false,
        approveTarget: null,
        approveForm: { paid: false, note: '' },
        /* 编辑赛事 */
        editDialog: false,
        editSaving: false,
        editForm: {},
        /* 重买 / Add-on */
        chargeDialog: false,
        chargeSaving: false,
        chargeType: 'rebuy',
        chargeEntry: null,
        chargeForm: { amountYuan: 0, paid: true, note: '' },
        /* 淘汰 */
        eliminateDialog: false,
        eliminateSaving: false,
        eliminateTarget: null,
        eliminateForm: { eliminatorEntryId: null, bountyType: 'STANDARD' },
        /* 盲注级别 */
        levelsDialog: false,
        levelsSaving: false,
        levelForm: { levels: [] },
        /* 手动记账 */
        ledgerDialog: false,
        ledgerSaving: false,
        ledgerForm: { category: 'FEE', entryId: null, amountYuan: 0, paid: true, note: '' },
        /* 座位 */
        drawDialog: false,
        drawSaving: false,
        drawForm: { tableCount: 1, seatsPerTable: 9 },
        balanceLoading: false,
        balanceMoves: [],
        moveDialog: false,
        moveSaving: false,
        moveForm: { entryId: null, playerName: '', tableNo: 1, seatNo: 1 },
        /* 结算 */
        finalizeDialog: false,
        finalizeSaving: false,
        finishOrder: [],
        useCustomPayouts: false,
        customPayouts: [],
        /* 计时 */
        timerBusy: false
      };
    },
    computed: {
      currency: function () {
        return this.tournament.currencySymbol || (this.$root && this.$root.currencySymbol) || '¥';
      },
      isDraft: function () {
        return this.tournament.status === 'DRAFT';
      },
      isRunning: function () {
        return this.tournament.status === 'RUNNING';
      },
      isFinished: function () {
        return this.tournament.status === 'FINISHED';
      },
      isCancelled: function () {
        return this.tournament.status === 'CANCELLED';
      },
      timerStatus: function () {
        return this.clock.timerStatus || 'IDLE';
      },
      isIdle: function () {
        return this.timerStatus === 'IDLE';
      },
      isPaused: function () {
        return this.timerStatus === 'PAUSED';
      },
      isOvertime: function () {
        return this.timerStatus === 'OVERTIME';
      },
      isTimerRunning: function () {
        return this.timerStatus === 'RUNNING';
      },
      isTimerFinished: function () {
        return this.timerStatus === 'FINISHED';
      },
      timerStarted: function () {
        return this.isTimerRunning || this.isPaused || this.isOvertime;
      },
      activeEntries: function () {
        return this.entries.filter(function (entry) { return entry.status === 'ACTIVE'; });
      },
      activeCount: function () {
        return this.activeEntries.length;
      },
      pendingRegistrations: function () {
        return this.registrations.filter(function (item) { return item.status === 'PENDING'; });
      },
      registrationRows: function () {
        return this.registrations.slice().sort(function (a, b) {
          var pa = a.status === 'PENDING' ? 0 : 1;
          var pb = b.status === 'PENDING' ? 0 : 1;
          if (pa !== pb) return pa - pb;
          return (b.id || 0) - (a.id || 0);
        });
      },
      rankedCount: function () {
        return this.entries.filter(function (entry) { return entry.status !== 'REENTERED'; }).length;
      },
      eliminatedForRanking: function () {
        var list = this.entries.filter(function (entry) { return entry.status === 'ELIMINATED'; });
        return list.slice().sort(function (a, b) {
          var ta = a.eliminatedAt || 0;
          var tb = b.eliminatedAt || 0;
          if (ta !== tb) return tb - ta;
          return (b.id || 0) - (a.id || 0);
        });
      },
      canRegister: function () {
        return !this.isFinished && !this.isCancelled && !this.tournament.registrationClosed
          && (this.isDraft || this.isRunning);
      },
      canOperate: function () {
        return this.isRunning && this.timerStarted;
      },
      canCloseRegistration: function () {
        return !this.isFinished && !this.isCancelled && !this.tournament.registrationClosed;
      },
      canFinalize: function () {
        return !this.isFinished && !this.isCancelled && this.entries.length > 0;
      },
      canDeleteTournament: function () {
        return this.isDraft && this.entries.length === 0;
      },
      canStart: function () {
        return this.isIdle && !this.isFinished && this.activeCount >= 2;
      },
      canPause: function () {
        return this.isTimerRunning || this.isOvertime;
      },
      canResume: function () {
        return this.isPaused;
      },
      canAdjustTime: function () {
        return this.timerStarted && !this.isTimerFinished;
      },
      canResetTimer: function () {
        return !this.isFinished && !this.isIdle && this.knockouts.length === 0;
      },
      autoAdvance: {
        get: function () {
          return !!(this.clock && this.clock.autoAdvance);
        },
        set: function (value) {
          this.changeAutoAdvance(value);
        }
      },
      displayRemainingMs: function () {
        var snapshot = this.clock || {};
        var base = Math.max(0, Number(snapshot.remainingMs || 0));
        var drift = Math.max(0, this.nowTick - Number(snapshot.serverNow || this.nowTick));
        if (snapshot.timerStatus === 'RUNNING') return Math.max(0, base - drift);
        return base;
      },
      displayOvertimeMs: function () {
        var snapshot = this.clock || {};
        var base = Math.max(0, Number(snapshot.overtimeMs || 0));
        var drift = Math.max(0, this.nowTick - Number(snapshot.serverNow || this.nowTick));
        return snapshot.timerStatus === 'OVERTIME' ? base + drift : 0;
      },
      timerText: function () {
        if (!this.clock) return '--:--';
        if (this.timerStatus === 'OVERTIME') return '+' + this.fmtDuration(this.displayOvertimeMs);
        if (this.timerStatus === 'FINISHED') return '00:00';
        if (this.timerStatus === 'IDLE') {
          var duration = Number(this.clock.durationSeconds || 0) * 1000;
          return this.fmtDuration(duration || this.clock.remainingMs || 0);
        }
        return this.fmtDuration(this.displayRemainingMs);
      },
      timerDanger: function () {
        return this.isOvertime || ((this.isTimerRunning || this.isPaused) && this.displayRemainingMs <= 60000);
      },
      timerProgress: function () {
        var snapshot = this.clock || {};
        if (this.timerStatus === 'OVERTIME' || this.timerStatus === 'FINISHED') return 100;
        var total = Number(snapshot.durationSeconds || 0) * 1000;
        if (total <= 0) return 0;
        var pct = (1 - this.displayRemainingMs / total) * 100;
        return Math.max(0, Math.min(100, pct));
      },
      currentBlindText: function () {
        var snapshot = this.clock || {};
        if (snapshot.isBreak) return '休息';
        if (!snapshot.smallBlind && !snapshot.bigBlind) return '--';
        var text = this.fmtNumber(snapshot.smallBlind || 0) + ' / ' + this.fmtNumber(snapshot.bigBlind || 0);
        if (snapshot.ante) text += '  (Ante ' + this.fmtNumber(snapshot.ante) + ')';
        return text;
      },
      nextBlindText: function () {
        var next = this.clock && this.clock.nextLevel;
        if (!next) return '已是最后一关';
        if (next.isBreak) return '休息';
        return this.fmtNumber(next.smallBlind || 0) + ' / ' + this.fmtNumber(next.bigBlind || 0);
      },
      registrationCostCents: function () {
        return (this.tournament.buyInCents || 0) + (this.tournament.feeCents || 0)
          + (this.tournament.bountyCents || 0);
      },
      avgChips: function () {
        if (!this.activeCount) return 0;
        var total = 0;
        this.activeEntries.forEach(function (entry) { total += entry.chips || 0; });
        return Math.round(total / this.activeCount);
      },
      activeBountyTotal: function () {
        var total = 0;
        this.activeEntries.forEach(function (entry) { total += entry.bountyCents || 0; });
        return total;
      },
      outstandingTotal: function () {
        var total = 0;
        this.entries.forEach(function (entry) { total += entry.outstandingChargeCents || 0; });
        return total;
      },
      ledgerRows: function () {
        var rows = (this.ledger.entries || []).slice();
        rows.sort(function (a, b) {
          return (b.createdAt || 0) - (a.createdAt || 0) || (b.id || 0) - (a.id || 0);
        });
        return rows;
      },
      awardRows: function () {
        return this.ledgerRows.filter(function (row) {
          return row.direction === 'AWARD' && !row.cancelled;
        });
      },
      eliminatorOptions: function () {
        var target = this.eliminateTarget;
        return this.activeEntries.filter(function (entry) {
          return !target || entry.id !== target.id;
        });
      },
      targetBountyCents: function () {
        return this.eliminateTarget ? (this.eliminateTarget.bountyCents || 0) : 0;
      },
      eliminateImmediateCents: function () {
        if (this.eliminateForm.bountyType === 'PROGRESSIVE') {
          return Math.floor(this.targetBountyCents / 2);
        }
        return this.targetBountyCents;
      },
      eliminateCarriedCents: function () {
        return this.targetBountyCents - this.eliminateImmediateCents;
      },
      chargeTitle: function () {
        return this.chargeType === 'addon' ? '购买 Add-on' : '重买筹码';
      },
      chargeChips: function () {
        return this.chargeType === 'addon'
          ? (this.tournament.addOnChips || 0)
          : (this.tournament.startingStack || 0);
      },
      hasSeatAssignments: function () {
        var assigned = false;
        (this.seating.tables || []).forEach(function (table) {
          (table.seats || []).forEach(function (seat) {
            if (seat.entryId) assigned = true;
          });
        });
        return assigned;
      },
      drawCapacity: function () {
        return Number(this.drawForm.tableCount || 0) * Number(this.drawForm.seatsPerTable || 0);
      },
      customPayoutSum: function () {
        var total = 0;
        this.customPayouts.forEach(function (row) {
          total += Poker.parseMoneyToCents(row.amountYuan || 0);
        });
        return total;
      },
      customPayoutBalanced: function () {
        return this.customPayoutSum === (this.ledger.prizePoolCents || 0);
      },
      customPayoutDiff: function () {
        return this.customPayoutSum - (this.ledger.prizePoolCents || 0);
      },
      timerTagType: function () {
        return {
          IDLE: 'info', RUNNING: 'success', PAUSED: 'warning', OVERTIME: 'danger', FINISHED: 'info'
        }[this.timerStatus] || 'info';
      }
    },
    watch: {
      '$route.params.id': function (value) {
        var next = Number(value);
        if (next && next !== this.id) {
          this.id = next;
          this.loadAll();
        }
      }
    },
    created: function () {
      this.id = this.$route && this.$route.params.id ? Number(this.$route.params.id) : null;
    },
    mounted: function () {
      var self = this;
      this.loadAll();
      this.__tickTimer = window.setInterval(function () {
        self.nowTick = Date.now();
      }, 500);
      this.__clockPoll = window.setInterval(function () {
        if (!document.hidden) self.refreshClock();
      }, 5000);
      this.__registrationPoll = window.setInterval(function () {
        if (!document.hidden && self.activeTab === 'entries') self.refreshRegistrations();
      }, 15000);
      this.__visibilityHandler = function () {
        if (!document.hidden) self.refreshClock();
      };
      document.addEventListener('visibilitychange', this.__visibilityHandler);
    },
    beforeDestroy: function () {
      if (this.__tickTimer) window.clearInterval(this.__tickTimer);
      if (this.__clockPoll) window.clearInterval(this.__clockPoll);
      if (this.__registrationPoll) window.clearInterval(this.__registrationPoll);
      if (this.__visibilityHandler) {
        document.removeEventListener('visibilitychange', this.__visibilityHandler);
      }
    },
    methods: {
      money: function (cents) {
        return this.fmtMoney(cents, this.currency);
      },
      loadAll: function (silent) {
        if (!PokerAuth.isLoggedIn()) return;
        if (!this.id) {
          this.$message.error('缺少赛事编号');
          return;
        }
        var self = this;
        if (!silent) this.loading = true;
        var base = '/api/tournaments/' + this.id;
        Promise.all([
          PokerApi.get(base),
          PokerApi.get(base + '/entries'),
          PokerApi.get(base + '/ledger'),
          PokerApi.get(base + '/knockouts'),
          PokerApi.get(base + '/seating'),
          PokerApi.get(base + '/payouts'),
          PokerApi.get(base + '/events?limit=40'),
          PokerApi.get('/api/structures'),
          PokerApi.get('/api/payout-templates'),
          PokerApi.get('/api/players'),
          PokerApi.get(base + '/registrations')
        ]).then(function (results) {
          var detail = results[0] || {};
          self.tournament = detail.tournament || {};
          self.structureName = detail.structureName || '';
          self.payoutTemplateName = detail.payoutTemplateName || '';
          self.levels = detail.levels || [];
          self.clock = detail.clock || {};
          self.entries = results[1] || [];
          self.ledger = results[2] || { players: [], transfers: [], entries: [] };
          self.knockouts = results[3] || [];
          self.seating = results[4] || { tables: [], unassigned: [] };
          self.projection = results[5] || { rows: [] };
          self.events = results[6] || [];
          self.structures = results[7] || [];
          self.payoutTemplates = results[8] || [];
          self.players = results[9] || [];
          self.registrations = results[10] || [];
          self.nowTick = Date.now();
          if (!self.drawDialog) {
            self.drawForm.tableCount = self.tournament.tableCount || 1;
            self.drawForm.seatsPerTable = self.tournament.seatsPerTable || 9;
          }
          if (!self.seating.tables) self.seating.tables = [];
          if (!self.seating.unassigned) self.seating.unassigned = [];
        }).catch(function (error) {
          if (error.status !== 401) self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.loading = false;
        });
      },
      applyClock: function (snapshot) {
        if (!snapshot) return;
        this.clock = snapshot;
        this.nowTick = Date.now();
      },
      refreshClock: function () {
        if (!this.id || !PokerAuth.isLoggedIn() || this.timerBusy) return;
        var self = this;
        PokerApi.get('/api/tournaments/' + this.id + '/timer').then(function (snapshot) {
          self.applyClock(snapshot);
        }).catch(function () { });
      },
      goClock: function () {
        this.$router.push('/clock/' + this.id);
      },
      printPage: function () {
        window.print();
      },
      levelBlindText: function (level) {
        if (!level || level.isBreak) return '—';
        var text = this.fmtNumber(level.smallBlind || 0) + ' / ' + this.fmtNumber(level.bigBlind || 0);
        if (level.ante) text += '  (Ante ' + this.fmtNumber(level.ante) + ')';
        return text;
      },
      levelRowClass: function (info) {
        var level = info.row;
        if (this.clock && level.id && level.id === this.clock.levelId) return 'current-level';
        return level.isBreak ? 'break-row' : '';
      },
      entryStatusType: function (status) {
        return this.statusType(status);
      },
      bountyTypeText: function (type) {
        return type === 'PROGRESSIVE' ? '渐进赏金' : '标准赏金';
      },
      payoutRankLabel: function (rank) {
        if (rank === 1) return '冠军';
        if (rank === 2) return '亚军';
        if (rank === 3) return '季军';
        return '第 ' + rank + ' 名';
      },
      playerPriorCount: function (playerId) {
        if (!playerId) return 0;
        return this.entries.filter(function (entry) { return entry.playerId === playerId; }).length;
      },
      /* ---------------- 概览 / 编辑 ---------------- */
      openEdit: function () {
        if (!this.isDraft) {
          this.$message.warning('只有草稿状态的赛事可以修改');
          return;
        }
        var t = this.tournament;
        this.editForm = {
          name: t.name,
          structureId: t.structureId,
          payoutTemplateId: t.payoutTemplateId || null,
          currencySymbol: t.currencySymbol || this.currency,
          buyInYuan: this.centsToYuan(t.buyInCents || 0),
          feeYuan: this.centsToYuan(t.feeCents || 0),
          bountyYuan: this.centsToYuan(t.bountyCents || 0),
          addOnYuan: this.centsToYuan(t.addOnCents || 0),
          addOnChips: t.addOnChips || 0,
          startingStack: t.startingStack || 10000,
          tableCount: t.tableCount || 1,
          seatsPerTable: t.seatsPerTable || 9,
          lateEntryUntilLevel: t.lateEntryUntilLevel || 1,
          maxReentries: t.maxReentries || 0,
          rebuyUntilLevel: t.rebuyUntilLevel || 1,
          addonUntilLevel: t.addonUntilLevel || 1,
          note: t.note || ''
        };
        this.editDialog = true;
      },
      submitEdit: function () {
        var self = this;
        if (this.editSaving) return;
        var form = this.editForm;
        if (!form.name || !form.name.trim()) {
          this.$message.warning('请输入赛事名称');
          return;
        }
        if (!form.structureId) {
          this.$message.warning('请选择盲注模板');
          return;
        }
        if (form.startingStack < 1) {
          this.$message.warning('起始筹码至少为 1');
          return;
        }
        if (!form.tableCount || form.tableCount < 1 || !form.seatsPerTable || form.seatsPerTable < 2) {
          this.$message.warning('请检查桌数与每桌座位数');
          return;
        }
        var request = {
          name: form.name.trim(),
          structureId: form.structureId,
          payoutTemplateId: form.payoutTemplateId || null,
          buyInCents: Poker.parseMoneyToCents(form.buyInYuan),
          feeCents: Poker.parseMoneyToCents(form.feeYuan),
          bountyCents: Poker.parseMoneyToCents(form.bountyYuan),
          addOnCents: Poker.parseMoneyToCents(form.addOnYuan),
          addOnChips: form.addOnChips || 0,
          startingStack: form.startingStack,
          tableCount: form.tableCount,
          seatsPerTable: form.seatsPerTable,
          lateEntryUntilLevel: form.lateEntryUntilLevel || 1,
          maxReentries: form.maxReentries || 0,
          rebuyUntilLevel: form.rebuyUntilLevel || 1,
          addonUntilLevel: form.addonUntilLevel || 1,
          currencySymbol: (form.currencySymbol || this.currency).trim(),
          note: form.note
        };
        this.editSaving = true;
        PokerApi.put('/api/tournaments/' + this.id, request).then(function () {
          self.$message.success('赛事信息已更新');
          self.editDialog = false;
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.editSaving = false;
        });
      },
      deleteTournament: function () {
        var self = this;
        if (!this.canDeleteTournament) return;
        this.$confirm('确定删除赛事「' + this.tournament.name + '」？删除后不可恢复。', '删除赛事', {
          type: 'warning', confirmButtonText: '删除', cancelButtonText: '取消'
        }).then(function () {
          PokerApi.del('/api/tournaments/' + self.id).then(function () {
            self.$message.success('赛事已删除');
            self.$router.push('/tournaments');
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          });
        }).catch(function () { });
      },
      closeRegistration: function () {
        var self = this;
        this.$confirm('截止后将不再接受新报名或重新报名，且无法重新开放。确定截止报名？', '截止报名', {
          type: 'warning', confirmButtonText: '截止报名', cancelButtonText: '取消'
        }).then(function () {
          PokerApi.post('/api/tournaments/' + self.id + '/close-registration').then(function () {
            self.$message.success('报名已截止');
            self.loadAll(true);
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          });
        }).catch(function () { });
      },
      /* ---------------- 盲注级别 ---------------- */
      openLevelsEditor: function () {
        if (!this.isDraft) {
          this.$message.warning('只有草稿状态的赛事可以修改级别');
          return;
        }
        this.levelForm.levels = this.levels.map(function (level) {
          return {
            isBreak: !!level.isBreak,
            smallBlind: level.smallBlind || 0,
            bigBlind: level.bigBlind || 0,
            ante: level.ante || 0,
            durationMinutes: Math.round((level.durationSeconds || 0) / 6) / 10,
            label: level.label || ''
          };
        });
        this.levelsDialog = true;
      },
      addLevel: function () {
        var levels = this.levelForm.levels;
        var previous = levels.length ? levels[levels.length - 1] : null;
        levels.push(newLevelFrom(previous, 100));
      },
      addLevelBreak: function () {
        this.levelForm.levels.push({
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
        var levels = this.levelForm.levels;
        if (target < 0 || target >= levels.length) return;
        var item = levels.splice(index, 1)[0];
        levels.splice(target, 0, item);
      },
      removeLevel: function (index) {
        if (this.levelForm.levels.length <= 1) {
          this.$message.warning('至少保留一个级别');
          return;
        }
        this.levelForm.levels.splice(index, 1);
      },
      saveLevels: function () {
        var self = this;
        if (this.levelsSaving) return;
        if (!this.levelForm.levels.length) {
          this.$message.warning('至少需要一个级别');
          return;
        }
        for (var i = 0; i < this.levelForm.levels.length; i++) {
          var level = this.levelForm.levels[i];
          if (!level.durationMinutes || level.durationMinutes * 60 < 1) {
            this.$message.warning('第 ' + (i + 1) + ' 个级别时长至少 1 秒');
            return;
          }
          if (!level.isBreak && level.bigBlind <= 0) {
            this.$message.warning('第 ' + (i + 1) + ' 个级别的大盲必须大于 0');
            return;
          }
        }
        var payload = this.levelForm.levels.map(function (level) {
          return {
            isBreak: !!level.isBreak,
            smallBlind: level.isBreak ? 0 : Math.round(Number(level.smallBlind || 0)),
            bigBlind: level.isBreak ? 0 : Math.round(Number(level.bigBlind || 0)),
            ante: level.isBreak ? 0 : Math.round(Number(level.ante || 0)),
            durationSeconds: Math.max(1, Math.round(Number(level.durationMinutes) * 60)),
            label: level.label || ''
          };
        });
        this.levelsSaving = true;
        PokerApi.put('/api/tournaments/' + this.id + '/levels', payload).then(function () {
          self.$message.success('盲注结构已保存');
          self.levelsDialog = false;
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.levelsSaving = false;
        });
      },
      /* ---------------- 报名 / 重买 / 淘汰 ---------------- */
      openRegister: function () {
        if (!this.canRegister) {
          this.$message.warning('当前不接受报名');
          return;
        }
        this.entryForm = {
          mode: this.players.length ? 'existing' : 'new',
          playerId: null,
          name: '',
          phone: '',
          paid: true,
          note: ''
        };
        this.entryDialog = true;
      },
      submitRegister: function () {
        var self = this;
        if (this.entrySaving) return;
        var form = this.entryForm;
        var payload = { paid: !!form.paid, note: form.note };
        if (form.mode === 'existing') {
          if (!form.playerId) {
            this.$message.warning('请选择玩家');
            return;
          }
          payload.playerId = form.playerId;
        } else {
          if (!form.name || !form.name.trim()) {
            this.$message.warning('请输入玩家名称');
            return;
          }
          payload.name = form.name.trim();
          payload.phone = form.phone;
        }
        this.entrySaving = true;
        PokerApi.post('/api/tournaments/' + this.id + '/entries', payload).then(function (entry) {
          self.$message.success('报名成功：' + (entry ? entry.playerName : ''));
          self.entryDialog = false;
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.entrySaving = false;
        });
      },
      refreshRegistrations: function () {
        var self = this;
        if (!this.id || !PokerAuth.isLoggedIn()) return;
        PokerApi.get('/api/tournaments/' + this.id + '/registrations').then(function (list) {
          self.registrations = list || [];
        }).catch(function () { });
      },
      openJoinQr: function () {
        var self = this;
        if (!this.canRegister) {
          this.$message.warning('当前不接受报名，二维码暂不可用');
          return;
        }
        this.joinUrl = '';
        this.joinQrError = '';
        this.joinDialog = true;
        Poker.resolvePublicBaseUrl().then(function (base) {
          self.joinUrl = base + '/#/join/' + self.id;
          self.$nextTick(function () {
            if (!Poker.renderQrCode(self.$refs.joinQrBox, self.joinUrl, 240)) {
              self.joinQrError = '当前浏览器无法生成二维码，请直接复制链接。';
            }
          });
        }).catch(function () {
          self.joinQrError = '无法获取对外访问地址，请先在系统设置中填写“对外访问地址”。';
        });
      },
      copyJoinUrl: function () {
        var self = this;
        if (!this.joinUrl) return;
        if (navigator.clipboard && navigator.clipboard.writeText) {
          navigator.clipboard.writeText(this.joinUrl).then(function () {
            self.$message.success('报名链接已复制');
          }).catch(function () {
            self.$message.warning('复制失败，请手动选择链接');
          });
          return;
        }
        var input = document.createElement('textarea');
        input.value = this.joinUrl;
        document.body.appendChild(input);
        input.select();
        try {
          document.execCommand('copy');
          self.$message.success('报名链接已复制');
        } catch (e) {
          self.$message.warning('复制失败，请手动选择链接');
        }
        document.body.removeChild(input);
      },
      openApprove: function (row) {
        this.approveTarget = row;
        this.approveForm = { paid: false, note: '' };
        this.approveDialog = true;
      },
      submitApprove: function () {
        var self = this;
        if (this.approveSaving || !this.approveTarget) return;
        this.approveSaving = true;
        PokerApi.post('/api/tournaments/' + this.id + '/registrations/' + this.approveTarget.id + '/approve', {
          paid: !!this.approveForm.paid,
          note: String(this.approveForm.note || '').trim()
        }).then(function () {
          self.$message.success('报名申请已通过，选手已加入比赛');
          self.approveDialog = false;
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.approveSaving = false;
        });
      },
      rejectRegistration: function (row) {
        var self = this;
        this.$prompt('可填写拒绝原因，选手不会收到站内通知。', '拒绝报名申请：' + row.name, {
          confirmButtonText: '确认拒绝',
          cancelButtonText: '取消',
          inputPlaceholder: '例如：名额已满 / 信息不完整',
          inputValue: ''
        }).then(function (result) {
          return PokerApi.post('/api/tournaments/' + self.id + '/registrations/' + row.id + '/reject', {
            note: result && result.value ? result.value.trim() : ''
          });
        }).then(function () {
          self.$message.success('报名申请已拒绝');
          self.loadAll(true);
        }).catch(function (error) {
          if (error && error !== 'cancel' && error !== 'close') {
            self.$message.error(Poker.errorMessage(error));
          }
        });
      },
      openScreen: function () {
        if (!this.id) return;
        var url = window.location.origin + window.location.pathname + '#/screen/' + this.id;
        window.open(url, '_blank');
      },
      registrationStatusText: function (status) {
        return this.statusText(status);
      },
      openRebuy: function (entry) {
        this.chargeType = 'rebuy';
        this.chargeEntry = entry;
        this.chargeForm = {
          amountYuan: this.centsToYuan(this.tournament.buyInCents || 0),
          paid: true,
          note: ''
        };
        this.chargeDialog = true;
      },
      openAddon: function (entry) {
        this.chargeType = 'addon';
        this.chargeEntry = entry;
        this.chargeForm = {
          amountYuan: this.centsToYuan(this.tournament.addOnCents || 0),
          paid: true,
          note: ''
        };
        this.chargeDialog = true;
      },
      submitCharge: function () {
        var self = this;
        if (this.chargeSaving || !this.chargeEntry) return;
        var amount = Poker.parseMoneyToCents(this.chargeForm.amountYuan);
        if (amount < 0) {
          this.$message.warning('金额不能为负数');
          return;
        }
        var url = '/api/tournaments/' + this.id + '/entries/' + this.chargeEntry.id
          + '/' + (this.chargeType === 'addon' ? 'addon' : 'rebuy');
        this.chargeSaving = true;
        PokerApi.post(url, { amountCents: amount, paid: !!this.chargeForm.paid, note: this.chargeForm.note })
          .then(function () {
            self.$message.success(self.chargeType === 'addon' ? 'Add-on 已记录' : '重买已记录');
            self.chargeDialog = false;
            self.loadAll(true);
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          }).finally(function () {
            self.chargeSaving = false;
          });
      },
      openEliminate: function (entry) {
        if (!this.isRunning) {
          this.$message.warning('赛事未在进行中');
          return;
        }
        if (this.activeCount <= 1) {
          this.$message.warning('只剩一名在场选手，不能淘汰');
          return;
        }
        this.eliminateTarget = entry;
        var other = this.activeEntries.filter(function (item) { return item.id !== entry.id; })[0];
        this.eliminateForm = {
          eliminatorEntryId: other ? other.id : null,
          bountyType: 'STANDARD'
        };
        this.eliminateDialog = true;
      },
      submitEliminate: function () {
        var self = this;
        if (this.eliminateSaving || !this.eliminateTarget) return;
        if (this.targetBountyCents > 0 && !this.eliminateForm.eliminatorEntryId) {
          this.$message.warning('该选手带有赏金，请选择淘汰者');
          return;
        }
        var url = '/api/tournaments/' + this.id + '/entries/' + this.eliminateTarget.id + '/eliminate';
        this.eliminateSaving = true;
        PokerApi.post(url, {
          eliminatorEntryId: this.eliminateForm.eliminatorEntryId || null,
          bountyType: this.eliminateForm.bountyType
        }).then(function () {
          self.$message.success(self.eliminateTarget.playerName + ' 已淘汰');
          self.eliminateDialog = false;
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.eliminateSaving = false;
        });
      },
      undoElimination: function () {
        var self = this;
        this.$confirm('撤销最近一次淘汰？该选手将回到比赛，相关赏金流水会回滚。', '撤销淘汰', {
          type: 'warning', confirmButtonText: '撤销', cancelButtonText: '取消'
        }).then(function () {
          PokerApi.post('/api/tournaments/' + self.id + '/entries/undo-elimination').then(function (entry) {
            self.$message.success('已撤销淘汰：' + (entry ? entry.playerName : ''));
            self.loadAll(true);
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          });
        }).catch(function () { });
      },
      /* ---------------- 手动记账 ---------------- */
      openLedgerDialog: function () {
        if (this.isFinished) {
          this.$message.warning('赛事已结束，不能新增记账');
          return;
        }
        this.ledgerForm = { category: 'FEE', entryId: null, amountYuan: 0, paid: true, note: '' };
        this.ledgerDialog = true;
      },
      submitLedger: function () {
        var self = this;
        if (this.ledgerSaving) return;
        var amount = Poker.parseMoneyToCents(this.ledgerForm.amountYuan);
        if (amount <= 0) {
          this.$message.warning('金额必须大于 0');
          return;
        }
        this.ledgerSaving = true;
        PokerApi.post('/api/tournaments/' + this.id + '/ledger', {
          category: this.ledgerForm.category,
          entryId: this.ledgerForm.entryId || null,
          amountCents: amount,
          paid: !!this.ledgerForm.paid,
          note: this.ledgerForm.note
        }).then(function () {
          self.$message.success('记账已保存');
          self.ledgerDialog = false;
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.ledgerSaving = false;
        });
      },
      setLedgerPaid: function (row, value) {
        var self = this;
        if (row.cancelled) return;
        PokerApi.put('/api/ledger/' + row.id, { paid: value }).then(function () {
          row.paid = value;
          self.$message.success(value ? '已标记为结清' : '已标记为未结清');
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
          self.loadAll(true);
        });
      },
      canCancelLedger: function (row) {
        if (!row || row.cancelled || this.isFinished) return false;
        return row.category === 'FEE' || row.category === 'FOOD' || row.category === 'REFUND';
      },
      cancelLedger: function (row) {
        var self = this;
        this.$confirm('作废这条记账？作废后不会计入汇总。', '作废记账', {
          type: 'warning', confirmButtonText: '作废', cancelButtonText: '取消'
        }).then(function () {
          PokerApi.post('/api/ledger/' + row.id + '/cancel').then(function () {
            self.$message.success('记账已作废');
            self.loadAll(true);
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          });
        }).catch(function () { });
      },
      ledgerAmountText: function (row) {
        var incoming = row.direction === 'AWARD' || row.category === 'REFUND';
        return (incoming ? '+' : '-') + this.money(row.amountCents || 0);
      },
      ledgerAmountClass: function (row) {
        var incoming = row.direction === 'AWARD' || row.category === 'REFUND';
        return incoming ? 'money-positive' : '';
      },
      /* ---------------- 座位 ---------------- */
      openDraw: function () {
        this.drawForm.tableCount = this.tournament.tableCount || 1;
        this.drawForm.seatsPerTable = this.tournament.seatsPerTable || 9;
        this.drawDialog = true;
      },
      submitDraw: function () {
        var self = this;
        if (this.drawSaving) return;
        if (this.drawCapacity < this.activeCount) {
          this.$message.warning('座位不足：需要 ' + this.activeCount + ' 个座位，当前只有 ' + this.drawCapacity + ' 个');
          return;
        }
        var doDraw = function () {
          self.drawSaving = true;
          PokerApi.post('/api/tournaments/' + self.id + '/seating/draw', {
            tableCount: self.drawForm.tableCount,
            seatsPerTable: self.drawForm.seatsPerTable
          }).then(function (seating) {
            self.seating = seating;
            self.balanceMoves = [];
            self.$message.success('座位抽签完成');
            self.drawDialog = false;
            self.loadAll(true);
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          }).finally(function () {
            self.drawSaving = false;
          });
        };
        if (this.hasSeatAssignments) {
          this.$confirm('重新抽签会覆盖当前所有座位安排，确定继续？', '重新抽签', {
            type: 'warning', confirmButtonText: '重新抽签', cancelButtonText: '取消'
          }).then(doDraw).catch(function () { });
        } else {
          doDraw();
        }
      },
      loadBalance: function () {
        var self = this;
        if (this.balanceLoading) return;
        this.balanceLoading = true;
        PokerApi.get('/api/tournaments/' + this.id + '/seating/balance').then(function (moves) {
          self.balanceMoves = moves || [];
          if (!self.balanceMoves.length) {
            self.$message.info('当前各桌人数已经平衡');
          }
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.balanceLoading = false;
        });
      },
      applyBalance: function () {
        var self = this;
        if (!this.balanceMoves.length) return;
        this.$confirm('应用这些调桌建议？将按照建议移动选手。', '平衡桌次', {
          type: 'info', confirmButtonText: '应用', cancelButtonText: '取消'
        }).then(function () {
          PokerApi.post('/api/tournaments/' + self.id + '/seating/balance/apply').then(function (seating) {
            self.seating = seating;
            self.balanceMoves = [];
            self.$message.success('已平衡桌次');
            self.loadAll(true);
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          });
        }).catch(function () { });
      },
      openSeat: function (table, seat) {
        if (seat.entryId) {
          this.openMove(seat);
        } else {
          this.$message.info('空位：请从下方未分座列表选择选手调整座位');
        }
      },
      openMove: function (seat) {
        this.moveForm = {
          entryId: seat.entryId,
          playerName: seat.playerName,
          tableNo: seat.tableNo || 1,
          seatNo: seat.seatNo || 1
        };
        this.moveDialog = true;
      },
      submitMove: function () {
        var self = this;
        if (this.moveSaving || !this.moveForm.entryId) return;
        var tableCount = this.seating.tableCount || this.tournament.tableCount || 1;
        var seatsPerTable = this.seating.seatsPerTable || this.tournament.seatsPerTable || 9;
        if (this.moveForm.tableNo < 1 || this.moveForm.tableNo > tableCount
          || this.moveForm.seatNo < 1 || this.moveForm.seatNo > seatsPerTable) {
          this.$message.warning('桌号或座位号超出范围');
          return;
        }
        this.moveSaving = true;
        PokerApi.put('/api/tournaments/' + this.id + '/seating/entries/' + this.moveForm.entryId, {
          tableNo: this.moveForm.tableNo,
          seatNo: this.moveForm.seatNo
        }).then(function (seating) {
          self.seating = seating;
          self.$message.success('座位已调整');
          self.moveDialog = false;
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.moveSaving = false;
        });
      },
      /* ---------------- 结算 ---------------- */
      openFinalize: function () {
        if (!this.canFinalize) return;
        var active = this.activeEntries.slice().sort(function (a, b) {
          return (b.chips || 0) - (a.chips || 0) || (a.id || 0) - (b.id || 0);
        });
        this.finishOrder = active.map(function (entry) {
          return { id: entry.id, name: entry.playerName, chips: entry.chips || 0 };
        });
        this.useCustomPayouts = false;
        var pool = this.ledger.prizePoolCents || 0;
        var rows = (this.projection.rows || []).map(function (row) {
          return { rank: row.rank, amountYuan: Math.round((row.amountCents || 0)) / 100 };
        });
        if (!rows.length && pool > 0) {
          rows = [{ rank: 1, amountYuan: Math.round(pool) / 100 }];
        }
        this.customPayouts = rows;
        this.finalizeDialog = true;
      },
      moveFinish: function (index, delta) {
        var target = index + delta;
        if (target < 0 || target >= this.finishOrder.length) return;
        var item = this.finishOrder.splice(index, 1)[0];
        this.finishOrder.splice(target, 0, item);
      },
      addCustomPayout: function () {
        var maxRank = 0;
        this.customPayouts.forEach(function (row) { maxRank = Math.max(maxRank, row.rank || 0); });
        if (maxRank >= this.rankedCount) {
          this.$message.warning('奖励名次不能超过参赛人次 ' + this.rankedCount);
          return;
        }
        this.customPayouts.push({ rank: maxRank + 1, amountYuan: 0 });
      },
      removeCustomPayout: function (index) {
        this.customPayouts.splice(index, 1);
      },
      payoutRankPlayer: function (rank) {
        if (rank <= this.finishOrder.length) return this.finishOrder[rank - 1].name;
        var index = rank - this.finishOrder.length - 1;
        var entry = this.eliminatedForRanking[index];
        return entry ? entry.playerName : '—';
      },
      submitFinalize: function () {
        var self = this;
        if (this.finalizeSaving) return;
        if (this.useCustomPayouts && !this.customPayoutBalanced) {
          this.$message.error('自定义奖金合计必须等于奖池');
          return;
        }
        this.$confirm('确认结束赛事？系统将锁定名次、发放剩余赏金并结束计时，此操作不可撤销。', '结束赛事', {
          type: 'warning', confirmButtonText: '确认结束', cancelButtonText: '取消'
        }).then(function () {
          self.doFinalize();
        }).catch(function () { });
      },
      doFinalize: function () {
        var self = this;
        var payload = {};
        if (this.finishOrder.length) {
          payload.finishOrder = this.finishOrder.map(function (item) { return item.id; });
        }
        if (this.useCustomPayouts) {
          payload.payouts = this.customPayouts.map(function (row) {
            return { rank: row.rank, amountCents: Poker.parseMoneyToCents(row.amountYuan || 0) };
          });
        }
        this.finalizeSaving = true;
        PokerApi.post('/api/tournaments/' + this.id + '/finalize', payload).then(function () {
          self.$message.success('赛事已结束，奖励已发放');
          self.finalizeDialog = false;
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
        }).finally(function () {
          self.finalizeSaving = false;
        });
      },
      /* ---------------- 计时控制 ---------------- */
      startTimer: function () {
        if (!this.canStart) {
          this.$message.warning(this.activeCount < 2 ? '至少需要 2 名在场选手' : '计时已经开始');
          return;
        }
        this.timerCommand('start');
      },
      pauseTimer: function () {
        this.timerCommand('pause');
      },
      resumeTimer: function () {
        this.timerCommand('resume');
      },
      nextLevel: function () {
        this.timerCommand('next');
      },
      previousLevel: function () {
        this.timerCommand('previous');
      },
      addMinute: function () {
        this.timerCommand('add-time', { seconds: 60 });
      },
      minusMinute: function () {
        this.timerCommand('add-time', { seconds: -60 });
      },
      resetTimer: function () {
        var self = this;
        this.$confirm('重置计时将回到第一关并清空已用时间，确定继续？', '重置计时', {
          type: 'warning', confirmButtonText: '重置', cancelButtonText: '取消'
        }).then(function () {
          self.timerCommand('reset');
        }).catch(function () { });
      },
      timerCommand: function (action, extra) {
        var self = this;
        if (this.timerBusy) return;
        var payload = { expectedVersion: this.clock.version };
        if (extra) {
          Object.keys(extra).forEach(function (key) { payload[key] = extra[key]; });
        }
        this.timerBusy = true;
        PokerApi.post('/api/tournaments/' + this.id + '/timer/' + action, payload).then(function (snapshot) {
          self.applyClock(snapshot);
          self.loadAll(true);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
          self.refreshClock();
          if (error.status === 409) self.loadAll(true);
        }).finally(function () {
          self.timerBusy = false;
        });
      },
      changeAutoAdvance: function (value) {
        var self = this;
        if (this.timerBusy || this.isFinished) return;
        this.clock.autoAdvance = value;
        this.timerBusy = true;
        PokerApi.post('/api/tournaments/' + this.id + '/timer/auto-advance', {
          expectedVersion: this.clock.version,
          enabled: value
        }).then(function (snapshot) {
          self.applyClock(snapshot);
        }).catch(function (error) {
          self.$message.error(Poker.errorMessage(error));
          self.refreshClock();
        }).finally(function () {
          self.timerBusy = false;
        });
      }
    },
    template: [
      '<div class="page" v-loading="loading">',
      '  <div class="empty-state" v-if="!tournament.id && !loading">',
      '    <div class="empty-icon"><i class="el-icon-trophy"></i></div>',
      '    <div>赛事不存在或已被删除</div>',
      '    <el-button class="mt-12" @click="$router.push(\'/tournaments\')">返回赛事列表</el-button>',
      '  </div>',
      '',
      '  <template v-if="tournament.id">',
      '    <div class="detail-head">',
      '      <div>',
      '        <div class="detail-title">',
      '          <h1>{{ tournament.name }}</h1>',
      '          <el-tag :type="statusType(tournament.status)" size="small">{{ statusText(tournament.status) }}</el-tag>',
      '          <el-tag :type="timerTagType" size="small" effect="plain">{{ statusText(timerStatus) }}</el-tag>',
      '          <el-tag v-if="tournament.registrationClosed" type="info" size="small" effect="plain">报名已截止</el-tag>',
      '        </div>',
      '        <div class="detail-meta">',
      '          盲注：{{ structureName || "—" }} · 奖励模板：{{ payoutTemplateName || "未选择" }}',
      '          <span v-if="tournament.startTime"> · 开始 {{ fmtDateTime(tournament.startTime) }}</span>',
      '          <span v-if="tournament.endTime"> · 结束 {{ fmtDateTime(tournament.endTime) }}</span>',
      '          <span> · 创建 {{ fmtDateTime(tournament.createdAt) }}</span>',
      '        </div>',
      '      </div>',
      '      <div class="detail-actions">',
      '        <el-button icon="el-icon-refresh" @click="loadAll">刷新</el-button>',
      '        <el-button icon="el-icon-video-camera" @click="goClock">大屏计时</el-button>',
      '        <el-button v-if="isDraft" icon="el-icon-edit" @click="openEdit">编辑赛事</el-button>',
      '        <el-button v-if="canCloseRegistration" type="warning" plain icon="el-icon-lock" @click="closeRegistration">截止报名</el-button>',
      '      </div>',
      '    </div>',
      '',
      '    <el-tabs v-model="activeTab" class="detail-tabs">',
      '      <el-tab-pane label="概览" name="overview">',
      '        <div class="grid-stats mb-12">',
      '          <div class="stat-card"><div class="stat-label">报名人次</div><div class="stat-value">{{ entries.length }}</div><div class="stat-sub">在场 {{ activeCount }} 人 · 淘汰 {{ eliminatedForRanking.length }} 人次</div></div>',
      '          <div class="stat-card"><div class="stat-label">奖池</div><div class="stat-value gold">{{ money(ledger.prizePoolCents) }}</div><div class="stat-sub">买入 / 重买 / Add-on</div></div>',
      '          <div class="stat-card"><div class="stat-label">赏金池</div><div class="stat-value green">{{ money(ledger.bountyPoolCents) }}</div><div class="stat-sub">剩余在场赏金 {{ money(activeBountyTotal) }}</div></div>',
      '          <div class="stat-card"><div class="stat-label">服务费收入</div><div class="stat-value">{{ money(ledger.feeTotalCents) }}</div><div class="stat-sub">餐费 {{ money(ledger.foodTotalCents) }}</div></div>',
      '          <div class="stat-card"><div class="stat-label">平均筹码</div><div class="stat-value">{{ fmtNumber(avgChips) }}</div><div class="stat-sub">按在场选手计算</div></div>',
      '        </div>',
      '',
      '        <div class="panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">赛事参数</div>',
      '            <span class="muted small" v-if="isDraft">草稿状态，可编辑参数与级别</span>',
      '          </div>',
      '          <el-descriptions :column="3" border size="small">',
      '            <el-descriptions-item label="买入">{{ money(tournament.buyInCents) }}</el-descriptions-item>',
      '            <el-descriptions-item label="服务费">{{ money(tournament.feeCents) }}</el-descriptions-item>',
      '            <el-descriptions-item label="赏金">{{ money(tournament.bountyCents) }}</el-descriptions-item>',
      '            <el-descriptions-item label="Add-on">{{ money(tournament.addOnCents) }} / {{ fmtNumber(tournament.addOnChips) }} 筹码</el-descriptions-item>',
      '            <el-descriptions-item label="起始筹码">{{ fmtNumber(tournament.startingStack) }}</el-descriptions-item>',
      '            <el-descriptions-item label="货币符号">{{ tournament.currencySymbol }}</el-descriptions-item>',
      '            <el-descriptions-item label="桌面">{{ tournament.tableCount }} 桌 × {{ tournament.seatsPerTable }} 座</el-descriptions-item>',
      '            <el-descriptions-item label="迟到报名截止">第 {{ tournament.lateEntryUntilLevel }} 级</el-descriptions-item>',
      '            <el-descriptions-item label="最多再报名">{{ tournament.maxReentries }} 次</el-descriptions-item>',
      '            <el-descriptions-item label="重买截止">第 {{ tournament.rebuyUntilLevel }} 级</el-descriptions-item>',
      '            <el-descriptions-item label="Add-on 截止">第 {{ tournament.addonUntilLevel }} 级</el-descriptions-item>',
      '            <el-descriptions-item label="报名状态">{{ tournament.registrationClosed ? "已截止" : "开放中" }}</el-descriptions-item>',
      '          </el-descriptions>',
      '          <div class="muted small mt-12" v-if="tournament.note">备注：{{ tournament.note }}</div>',
      '        </div>',
      '',
      '        <div class="panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">当前计时</div>',
      '            <el-button type="text" @click="activeTab = \'timer\'">进入计时控制 <i class="el-icon-arrow-right"></i></el-button>',
      '          </div>',
      '          <div class="overview-clock">',
      '            <div class="overview-clock-main">',
      '              <div class="muted small">{{ clock.levelLabel || "—" }} · 第 {{ clock.levelOrder || 0 }} / {{ clock.levelCount || 0 }} 级</div>',
      '              <div class="overview-timer" :class="{ danger: timerDanger }">{{ timerText }}</div>',
      '              <el-progress :percentage="timerProgress" :show-text="false" :stroke-width="6"></el-progress>',
      '            </div>',
      '            <div class="overview-clock-side">',
      '              <div class="kv-item"><span class="kv-label">当前盲注</span><span class="kv-value text-gold">{{ currentBlindText }}</span></div>',
      '              <div class="kv-item"><span class="kv-label">下一级别</span><span class="kv-value">{{ nextBlindText }}</span></div>',
      '              <div class="kv-item"><span class="kv-label">计时状态</span><span class="kv-value">{{ statusText(timerStatus) }}</span></div>',
      '              <div class="kv-item"><span class="kv-label">自动前进</span><span class="kv-value">{{ autoAdvance ? "已开启" : "已关闭" }}</span></div>',
      '            </div>',
      '          </div>',
      '        </div>',
      '',
      '        <div class="panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">最近动态</div>',
      '            <span class="muted small">{{ events.length }} 条</span>',
      '          </div>',
      '          <div class="event-list detail-event-list" v-if="events.length">',
      '            <div class="event-row" v-for="(event, index) in events" :key="index">',
      '              <span class="time">{{ fmtTime(event.createdAt) }}</span>',
      '              <span class="type">{{ eventType(event.type) }}</span>',
      '              <span class="msg">{{ event.message }}</span>',
      '            </div>',
      '          </div>',
      '          <div class="empty-state" v-else>暂无动态</div>',
      '        </div>',
      '',
      '        <div class="panel" v-if="isDraft">',
      '          <div class="panel-header"><div class="panel-title">草稿设置</div></div>',
      '          <div class="muted small">赛事开始前可以调整买入、模板、盲注级别和报名规则。已有报名后不能更换盲注模板；删除赛事需要没有报名记录。</div>',
      '          <div class="mt-12 flex gap-8">',
      '            <el-button type="primary" icon="el-icon-edit" @click="openEdit">编辑赛事参数</el-button>',
      '            <el-button icon="el-icon-s-operation" @click="openLevelsEditor">编辑盲注级别</el-button>',
      '            <el-button type="danger" plain icon="el-icon-delete" :disabled="!canDeleteTournament" @click="deleteTournament">删除赛事</el-button>',
      '          </div>',
      '        </div>',
      '      </el-tab-pane>',
      '',
      '      <el-tab-pane label="盲注级别" name="levels">',
      '        <div class="page-toolbar no-print">',
      '          <div class="toolbar-left">',
      '            <span class="muted small">共 {{ levels.length }} 个级别 · 总时长 {{ levels.length ? secondsToLabel(levels.reduce(function (sum, item) { return sum + (item.durationSeconds || 0); }, 0)) : "0 分钟" }}</span>',
      '          </div>',
      '          <div class="toolbar-right">',
      '            <el-button v-if="isDraft" type="primary" icon="el-icon-edit" @click="openLevelsEditor">编辑级别</el-button>',
      '          </div>',
      '        </div>',
      '        <div class="panel">',
      '          <el-table :data="levels" size="medium" stripe :row-class-name="levelRowClass" empty-text="暂无级别">',
      '            <el-table-column prop="levelOrder" label="序号" width="70" align="center"></el-table-column>',
      '            <el-table-column label="类型" width="90" align="center">',
      '              <template slot-scope="scope">',
      '                <el-tag v-if="scope.row.isBreak" size="mini" type="warning">休息</el-tag>',
      '                <span v-else class="muted">游戏</span>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column prop="label" label="级别名称" min-width="150"></el-table-column>',
      '            <el-table-column label="盲注" min-width="160">',
      '              <template slot-scope="scope"><span class="text-gold mono">{{ levelBlindText(scope.row) }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="时长" width="120" align="right">',
      '              <template slot-scope="scope">{{ secondsToLabel(scope.row.durationSeconds) }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="状态" width="100" align="center">',
      '              <template slot-scope="scope">',
      '                <el-tag v-if="clock.levelId === scope.row.id" size="mini" type="success">当前</el-tag>',
      '                <span v-else class="muted">—</span>',
      '              </template>',
      '            </el-table-column>',
      '          </el-table>',
      '        </div>',
      '      </el-tab-pane>',
      '',
      '      <el-tab-pane name="entries">',
      '        <span slot="label">报名与记账 <el-badge :value="entries.length" :hidden="!entries.length" type="warning" class="tab-badge"></el-badge><el-badge v-if="pendingRegistrations.length" :value="pendingRegistrations.length" type="danger" class="tab-badge pending-tab-badge"></el-badge></span>',
      '        <div class="page-toolbar no-print">',
      '          <div class="toolbar-left">',
      '            <el-button type="primary" icon="el-icon-plus" :disabled="!canRegister" @click="openRegister">报名</el-button>',
      '            <el-button icon="el-icon-picture-outline" :disabled="!canRegister" @click="openJoinQr">报名二维码</el-button>',
      '            <el-button icon="el-icon-monitor" @click="openScreen">投屏页</el-button>',
      '            <el-button icon="el-icon-refresh-left" @click="undoElimination" :disabled="!knockouts.length || isFinished">撤销最近淘汰</el-button>',
      '            <el-button icon="el-icon-document-add" @click="openLedgerDialog" :disabled="isFinished">新增记账</el-button>',
      '          </div>',
      '          <div class="toolbar-right">',
      '            <span class="muted small" v-if="!canRegister">当前不接受报名</span>',
      '            <span class="muted small" v-if="outstandingTotal > 0">待收合计 <span class="text-red">{{ money(outstandingTotal) }}</span></span>',
      '          </div>',
      '        </div>',
      '        <div class="panel registration-panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">自助报名审核',
      '              <el-tag v-if="pendingRegistrations.length" size="mini" type="danger" effect="dark">待审 {{ pendingRegistrations.length }}</el-tag>',
      '            </div>',
      '            <div class="flex gap-8">',
      '              <span class="muted small">选手扫码提交后，管理员审核通过才会生成正式报名</span>',
      '              <el-button type="text" icon="el-icon-refresh" @click="refreshRegistrations">刷新</el-button>',
      '            </div>',
      '          </div>',
      '          <el-table :data="registrationRows" size="small" stripe max-height="300" empty-text="暂无自助报名申请">',
      '            <el-table-column label="申请人" min-width="140">',
      '              <template slot-scope="scope">',
      '                <div class="tournament-name-cell">',
      '                  <span class="name">{{ scope.row.name }}</span>',
      '                  <span class="sub">{{ scope.row.phone || "未留电话" }}</span>',
      '                </div>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column prop="note" label="备注" min-width="130" show-overflow-tooltip>',
      '              <template slot-scope="scope"><span class="muted">{{ scope.row.note || "—" }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="提交时间" width="150">',
      '              <template slot-scope="scope"><span class="muted">{{ fmtDateTime(scope.row.createdAt) }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="状态" width="90" align="center">',
      '              <template slot-scope="scope">',
      '                <el-tag size="mini" :type="statusType(scope.row.status)">{{ statusText(scope.row.status) }}</el-tag>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="审核结果" min-width="150" show-overflow-tooltip>',
      '              <template slot-scope="scope">',
      '                <span v-if="scope.row.status === \'APPROVED\'" class="text-green">已生成报名 #{{ scope.row.entryId }}</span>',
      '                <span v-else-if="scope.row.status === \'REJECTED\'" class="muted">{{ scope.row.decisionNote || "已拒绝" }}</span>',
      '                <span v-else class="muted">等待审核</span>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="操作" width="130" align="center">',
      '              <template slot-scope="scope">',
      '                <template v-if="scope.row.status === \'PENDING\'">',
      '                  <el-button type="text" size="mini" class="text-green" @click="openApprove(scope.row)">通过</el-button>',
      '                  <el-button type="text" size="mini" class="text-red" @click="rejectRegistration(scope.row)">拒绝</el-button>',
      '                </template>',
      '                <span v-else class="muted small">已处理</span>',
      '              </template>',
      '            </el-table-column>',
      '          </el-table>',
      '        </div>',
      '        <div class="grid-stats mb-12">',
      '          <div class="stat-card"><div class="stat-label">报名人次</div><div class="stat-value">{{ entries.length }}</div><div class="stat-sub">在场 {{ activeCount }}</div></div>',
      '          <div class="stat-card"><div class="stat-label">应缴总额</div><div class="stat-value">{{ money(ledger.totalChargesCents) }}</div><div class="stat-sub">含服务费 / 餐费</div></div>',
      '          <div class="stat-card"><div class="stat-label">已发出奖励</div><div class="stat-value gold">{{ money(ledger.totalAwardsCents) }}</div><div class="stat-sub">奖金 + 赏金</div></div>',
      '          <div class="stat-card"><div class="stat-label">待收金额</div><div class="stat-value" :class="outstandingTotal > 0 ? \'text-red\' : \'text-green\'">{{ money(outstandingTotal) }}</div><div class="stat-sub">未结清报名费</div></div>',
      '        </div>',
      '',
      '        <div class="panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">参赛名单</div>',
      '            <span class="muted small">重买 / Add-on 需计时进行中，并受截止级别限制</span>',
      '          </div>',
      '          <el-table :data="entries" size="small" stripe empty-text="还没有选手报名" max-height="560">',
      '            <el-table-column prop="entryNo" label="#" width="55" align="center"></el-table-column>',
      '            <el-table-column label="玩家" min-width="140">',
      '              <template slot-scope="scope">',
      '                <div class="tournament-name-cell">',
      '                  <span class="name">{{ scope.row.playerName }}</span>',
      '                  <span class="sub">报名 {{ fmtDateTime(scope.row.createdAt) }}</span>',
      '                </div>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="状态" width="86" align="center">',
      '              <template slot-scope="scope">',
      '                <el-tag size="mini" :type="entryStatusType(scope.row.status)">{{ statusText(scope.row.status) }}</el-tag>',
      '                <div v-if="scope.row.finishRank" class="muted small">第 {{ scope.row.finishRank }} 名</div>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="座位" width="82" align="center">',
      '              <template slot-scope="scope">',
      '                <span v-if="scope.row.tableNo">{{ scope.row.tableNo }} 桌 {{ scope.row.seatNo }} 号</span>',
      '                <span v-else class="muted">未分座</span>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="筹码" width="95" align="right">',
      '              <template slot-scope="scope">{{ fmtNumber(scope.row.chips) }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="赏金" width="95" align="right">',
      '              <template slot-scope="scope"><span class="text-green">{{ money(scope.row.bountyCents) }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="重买/Add-on" width="108" align="right">',
      '              <template slot-scope="scope"><span class="muted">{{ scope.row.rebuyCount || 0 }} / {{ scope.row.addonCount || 0 }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="应缴 / 已收" width="130" align="right">',
      '              <template slot-scope="scope">',
      '                <div>{{ money(scope.row.totalChargeCents) }}</div>',
      '                <div class="small" :class="scope.row.outstandingChargeCents > 0 ? \'text-red\' : \'text-green\'">',
      '                  已收 {{ money(scope.row.paidChargeCents) }}',
      '                </div>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="奖励 / 净额" width="130" align="right">',
      '              <template slot-scope="scope">',
      '                <div class="text-gold">{{ money(scope.row.awardCents) }}</div>',
      '                <div class="small" :class="(scope.row.netCents || 0) >= 0 ? \'money-positive\' : \'money-negative\'">{{ money(scope.row.netCents) }}</div>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="操作" width="225" fixed="right">',
      '              <template slot-scope="scope">',
      '                <div class="entry-actions" v-if="scope.row.status === \'ACTIVE\'">',
      '                  <el-button type="text" size="mini" :disabled="!canOperate || isFinished" @click="openRebuy(scope.row)">重买</el-button>',
      '                  <el-button type="text" size="mini" :disabled="!canOperate || isFinished || scope.row.addonCount > 0" @click="openAddon(scope.row)">Add-on</el-button>',
      '                  <el-button type="text" size="mini" class="text-red" :disabled="!isRunning || isFinished || activeCount <= 1" @click="openEliminate(scope.row)">淘汰</el-button>',
      '                </div>',
      '                <span v-else class="muted small">—</span>',
      '              </template>',
      '            </el-table-column>',
      '          </el-table>',
      '        </div>',
      '',
      '        <div class="panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">账目明细</div>',
      '            <div class="flex gap-8">',
      '              <span class="muted small">共 {{ ledgerRows.length }} 条</span>',
      '              <el-button type="text" @click="openLedgerDialog" :disabled="isFinished">新增记账</el-button>',
      '            </div>',
      '          </div>',
      '          <el-table :data="ledgerRows" size="small" stripe max-height="440" empty-text="暂无账目">',
      '            <el-table-column label="时间" width="145">',
      '              <template slot-scope="scope"><span class="muted">{{ fmtDateTime(scope.row.createdAt) }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="玩家" width="120" show-overflow-tooltip>',
      '              <template slot-scope="scope">{{ scope.row.playerName || "—" }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="类型" width="95">',
      '              <template slot-scope="scope"><el-tag size="mini" :type="categoryType(scope.row.category)">{{ categoryText(scope.row.category) }}</el-tag></template>',
      '            </el-table-column>',
      '            <el-table-column label="金额" width="120" align="right">',
      '              <template slot-scope="scope">',
      '                <span :class="[ledgerAmountClass(scope.row), { \'ledger-cancelled\': scope.row.cancelled }]">{{ ledgerAmountText(scope.row) }}</span>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="结清" width="80" align="center">',
      '              <template slot-scope="scope">',
      '                <el-switch :value="!!scope.row.paid" :disabled="scope.row.cancelled" @change="setLedgerPaid(scope.row, $event)"></el-switch>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column prop="note" label="备注" min-width="160" show-overflow-tooltip></el-table-column>',
      '            <el-table-column label="状态" width="80" align="center">',
      '              <template slot-scope="scope">',
      '                <el-tag v-if="scope.row.cancelled" size="mini" type="info">已作废</el-tag>',
      '                <span v-else class="muted small">有效</span>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="操作" width="80" align="center">',
      '              <template slot-scope="scope">',
      '                <el-button v-if="canCancelLedger(scope.row)" type="text" size="mini" class="text-red" @click="cancelLedger(scope.row)">作废</el-button>',
      '                <span v-else class="muted small">—</span>',
      '              </template>',
      '            </el-table-column>',
      '          </el-table>',
      '        </div>',
      '      </el-tab-pane>',
      '',
      '      <el-tab-pane label="淘汰与赏金" name="knockouts">',
      '        <div class="page-toolbar no-print">',
      '          <div class="toolbar-left">',
      '            <span class="muted small">标准赏金全额发给淘汰者；渐进赏金立即发一半，另一半加入淘汰者赏金，最终结算时发放</span>',
      '          </div>',
      '          <div class="toolbar-right">',
      '            <el-button icon="el-icon-refresh-left" :disabled="!knockouts.length || isFinished" @click="undoElimination">撤销最近淘汰</el-button>',
      '          </div>',
      '        </div>',
      '        <div class="grid-stats mb-12">',
      '          <div class="stat-card"><div class="stat-label">淘汰人次</div><div class="stat-value">{{ knockouts.length }}</div><div class="stat-sub">在场 {{ activeCount }} 人</div></div>',
      '          <div class="stat-card"><div class="stat-label">已发赏金</div><div class="stat-value gold">{{ money(knockouts.reduce(function (sum, item) { return sum + (item.immediateCents || 0); }, 0)) }}</div><div class="stat-sub">立即发放部分</div></div>',
      '          <div class="stat-card"><div class="stat-label">渐进累积</div><div class="stat-value green">{{ money(knockouts.reduce(function (sum, item) { return sum + (item.carriedCents || 0); }, 0)) }}</div><div class="stat-sub">转移到淘汰者赏金</div></div>',
      '          <div class="stat-card"><div class="stat-label">在场剩余赏金</div><div class="stat-value">{{ money(activeBountyTotal) }}</div><div class="stat-sub">结算时发放</div></div>',
      '        </div>',
      '        <div class="panel">',
      '          <div class="panel-header"><div class="panel-title">淘汰记录</div></div>',
      '          <el-table :data="knockouts" size="medium" stripe empty-text="暂无淘汰记录">',
      '            <el-table-column label="被淘汰" min-width="140">',
      '              <template slot-scope="scope"><span class="strong">{{ scope.row.eliminatedName }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="淘汰者" min-width="140">',
      '              <template slot-scope="scope">{{ scope.row.eliminatorName || "—" }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="赏金类型" width="110" align="center">',
      '              <template slot-scope="scope">',
      '                <el-tag size="mini" :type="scope.row.bountyType === \'PROGRESSIVE\' ? \'warning\' : \'success\'">{{ bountyTypeText(scope.row.bountyType) }}</el-tag>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="立即发放" width="120" align="right">',
      '              <template slot-scope="scope"><span class="text-gold">{{ money(scope.row.immediateCents) }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="带入赏金" width="120" align="right">',
      '              <template slot-scope="scope"><span class="text-green">{{ money(scope.row.carriedCents) }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="时间" width="160">',
      '              <template slot-scope="scope">{{ fmtDateTime(scope.row.createdAt) }}</template>',
      '            </el-table-column>',
      '          </el-table>',
      '        </div>',
      '      </el-tab-pane>',
      '',
      '      <el-tab-pane label="座位管理" name="seating">',
      '        <div class="page-toolbar no-print">',
      '          <div class="toolbar-left">',
      '            <el-button type="primary" icon="el-icon-s-grid" :disabled="isFinished || !activeCount" @click="openDraw">抽签分桌</el-button>',
      '            <el-button icon="el-icon-sort" :loading="balanceLoading" :disabled="isFinished || !activeCount" @click="loadBalance">平衡建议</el-button>',
      '            <el-button v-if="balanceMoves.length" type="success" icon="el-icon-check" @click="applyBalance">应用建议</el-button>',
      '          </div>',
      '          <div class="toolbar-right muted small">',
      '            当前 {{ seating.tableCount || tournament.tableCount }} 桌 × {{ seating.seatsPerTable || tournament.seatsPerTable }} 座 · 已分座 {{ activeCount - (seating.unassigned || []).length }} / {{ activeCount }}',
      '          </div>',
      '        </div>',
      '        <el-alert v-if="activeCount > (seating.tableCount || tournament.tableCount) * (seating.seatsPerTable || tournament.seatsPerTable)"',
      '          type="warning" :closable="false" show-icon class="mb-12"',
      '          :title="\'座位不足：在场 \' + activeCount + \' 人，当前容量 \' + ((seating.tableCount || tournament.tableCount) * (seating.seatsPerTable || tournament.seatsPerTable)) + \' 人\'"></el-alert>',
      '        <div class="seat-tables" v-if="seating.tables && seating.tables.length">',
      '          <div class="seat-table-card" v-for="table in seating.tables" :key="table.tableNo">',
      '            <div class="seat-table-title">',
      '              <span>{{ table.tableNo }} 号桌</span>',
      '              <span class="muted small">{{ table.seats.filter(function (seat) { return !!seat.entryId; }).length }} / {{ table.capacity }} 人</span>',
      '            </div>',
      '            <div class="seat-grid">',
      '              <div class="seat-cell" v-for="seat in table.seats" :key="seat.seatNo"',
      '                :class="{ occupied: !!seat.entryId }" @click="openSeat(table, seat)">',
      '                <div class="seat-no">{{ seat.seatNo }} 号位</div>',
      '                <template v-if="seat.entryId">',
      '                  <div class="seat-name">{{ seat.playerName }}</div>',
      '                  <div class="seat-chips">{{ fmtNumber(seat.chips) }} 筹码</div>',
      '                </template>',
      '                <div v-else class="muted small" style="margin-top:8px">空位</div>',
      '              </div>',
      '            </div>',
      '          </div>',
      '        </div>',
      '        <div class="panel" v-if="seating.unassigned && seating.unassigned.length">',
      '          <div class="panel-header">',
      '            <div class="panel-title">未分座选手</div>',
      '            <span class="muted small">{{ seating.unassigned.length }} 人</span>',
      '          </div>',
      '          <div class="unassigned-list">',
      '            <div class="unassigned-item" v-for="seat in seating.unassigned" :key="seat.entryId">',
      '              <span class="strong">{{ seat.playerName }}</span>',
      '              <span class="muted small">{{ fmtNumber(seat.chips) }} 筹码</span>',
      '              <el-button type="text" size="small" @click="openMove(seat)">安排座位</el-button>',
      '            </div>',
      '          </div>',
      '        </div>',
      '        <div class="panel" v-if="balanceMoves.length">',
      '          <div class="panel-header">',
      '            <div class="panel-title">平衡建议</div>',
      '            <el-button type="success" size="small" @click="applyBalance">应用建议</el-button>',
      '          </div>',
      '          <div class="transfer-list">',
      '            <div class="transfer-item" v-for="move in balanceMoves" :key="move.entryId">',
      '              <span class="strong">{{ move.playerName }}</span>',
      '              <span class="arrow">{{ move.fromTable }} 号桌 →</span>',
      '              <span>{{ move.toTable }} 号桌 {{ move.toSeat }} 号位</span>',
      '            </div>',
      '          </div>',
      '        </div>',
      '      </el-tab-pane>',
      '',
      '      <el-tab-pane label="奖励与结算" name="payouts">',
      '        <div class="page-toolbar no-print">',
      '          <div class="toolbar-left">',
      '            <el-button type="primary" icon="el-icon-trophy" :disabled="!canFinalize" @click="openFinalize">结束赛事 / 结算</el-button>',
      '            <el-button icon="el-icon-printer" @click="printPage">打印结算单</el-button>',
      '          </div>',
      '          <div class="toolbar-right">',
      '            <el-tag :type="ledger.balanced ? \'success\' : \'info\'" size="small">',
      '              {{ ledger.balanced ? "账目已平衡" : "赛事进行中 / 未平衡" }}',
      '            </el-tag>',
      '          </div>',
      '        </div>',
      '        <div class="grid-stats mb-12">',
      '          <div class="stat-card"><div class="stat-label">计奖人次</div><div class="stat-value">{{ projection.entries || rankedCount }}</div><div class="stat-sub">不含被再报名替代的记录</div></div>',
      '          <div class="stat-card"><div class="stat-label">奖池</div><div class="stat-value gold">{{ money(ledger.prizePoolCents) }}</div><div class="stat-sub">奖励名额 {{ projection.paidPlaces || 0 }}</div></div>',
      '          <div class="stat-card"><div class="stat-label">已发奖励</div><div class="stat-value green">{{ money(ledger.totalAwardsCents) }}</div><div class="stat-sub">奖金 + 赏金</div></div>',
      '          <div class="stat-card"><div class="stat-label">赏金池</div><div class="stat-value">{{ money(ledger.bountyPoolCents) }}</div><div class="stat-sub">剩余 {{ money(activeBountyTotal) }}</div></div>',
      '        </div>',
      '',
      '        <div class="panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">奖励投影</div>',
      '            <span class="muted small">{{ isFinished ? "最终奖励以下方已发记录为准" : "按当前报名人次与奖池计算" }}</span>',
      '          </div>',
      '          <el-table :data="projection.rows" size="medium" stripe empty-text="暂无奖励配置">',
      '            <el-table-column label="名次" width="120">',
      '              <template slot-scope="scope"><span class="text-gold strong">{{ payoutRankLabel(scope.row.rank) }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="比例" width="120" align="right">',
      '              <template slot-scope="scope">{{ scope.row.percentage }}%</template>',
      '            </el-table-column>',
      '            <el-table-column label="金额" width="150" align="right">',
      '              <template slot-scope="scope"><span class="text-gold mono">{{ money(scope.row.amountCents) }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="选手" min-width="140">',
      '              <template slot-scope="scope">{{ scope.row.playerName || "待定" }}</template>',
      '            </el-table-column>',
      '          </el-table>',
      '        </div>',
      '',
      '        <div class="panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">玩家结算</div>',
      '            <span class="muted small">净额 = 奖金 + 赏金 − 游戏投入</span>',
      '          </div>',
      '          <el-table :data="ledger.players" size="small" stripe empty-text="暂无结算数据">',
      '            <el-table-column prop="playerName" label="玩家" min-width="130"></el-table-column>',
      '            <el-table-column label="人次" width="64" align="right">',
      '              <template slot-scope="scope">{{ scope.row.entries || 0 }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="应缴" width="110" align="right">',
      '              <template slot-scope="scope">{{ money(scope.row.chargesCents) }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="已收" width="110" align="right">',
      '              <template slot-scope="scope">{{ money(scope.row.chargesPaidCents) }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="待收" width="100" align="right">',
      '              <template slot-scope="scope">',
      '                <span :class="scope.row.chargesOutstandingCents > 0 ? \'money-negative\' : \'\'">{{ money(scope.row.chargesOutstandingCents) }}</span>',
      '              </template>',
      '            </el-table-column>',
      '            <el-table-column label="奖励" width="120" align="right">',
      '              <template slot-scope="scope"><span class="text-gold">{{ money(scope.row.awardsCents) }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column label="退款" width="100" align="right">',
      '              <template slot-scope="scope">{{ money(scope.row.refundCents) }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="净额" width="120" align="right" fixed="right">',
      '              <template slot-scope="scope">',
      '                <span :class="(scope.row.netCents || 0) >= 0 ? \'money-positive\' : \'money-negative\'">{{ money(scope.row.netCents) }}</span>',
      '              </template>',
      '            </el-table-column>',
      '          </el-table>',
      '        </div>',
      '',
      '        <div class="panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">建议转账</div>',
      '            <span class="muted small">按最少笔数生成（比赛内玩家之间）</span>',
      '          </div>',
      '          <div class="transfer-list" v-if="ledger.transfers && ledger.transfers.length">',
      '            <div class="transfer-item" v-for="(transfer, index) in ledger.transfers" :key="index">',
      '              <span class="strong">{{ transfer.fromPlayerName }}</span>',
      '              <span class="arrow">→</span>',
      '              <span class="strong">{{ transfer.toPlayerName }}</span>',
      '              <span class="text-gold" style="margin-left:auto">{{ money(transfer.amountCents) }}</span>',
      '            </div>',
      '          </div>',
      '          <div class="empty-state" v-else>暂无转账建议</div>',
      '        </div>',
      '',
      '        <div class="panel" v-if="awardRows.length">',
      '          <div class="panel-header"><div class="panel-title">已发奖励记录</div></div>',
      '          <el-table :data="awardRows" size="small" stripe max-height="360">',
      '            <el-table-column label="玩家" width="130">',
      '              <template slot-scope="scope">{{ scope.row.playerName || "—" }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="类型" width="100">',
      '              <template slot-scope="scope"><el-tag size="mini" type="warning">{{ categoryText(scope.row.category) }}</el-tag></template>',
      '            </el-table-column>',
      '            <el-table-column label="金额" width="130" align="right">',
      '              <template slot-scope="scope"><span class="text-gold">{{ money(scope.row.amountCents) }}</span></template>',
      '            </el-table-column>',
      '            <el-table-column prop="note" label="说明" min-width="180"></el-table-column>',
      '            <el-table-column label="时间" width="150">',
      '              <template slot-scope="scope">{{ fmtDateTime(scope.row.createdAt) }}</template>',
      '            </el-table-column>',
      '          </el-table>',
      '        </div>',
      '',
      '        <div class="panel" v-if="isFinished">',
      '          <el-alert type="success" :closable="false" show-icon',
      '            :title="\'赛事已结束：冠军 \' + (entries.filter(function (entry) { return entry.finishRank === 1; })[0] || {}).playerName"></el-alert>',
      '        </div>',
      '      </el-tab-pane>',
      '',
      '      <el-tab-pane label="计时控制" name="timer">',
      '        <div class="panel timer-control-panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">计时控制台</div>',
      '            <span class="muted small">版本 {{ clock.version || 0 }} · 服务端时间 {{ fmtTime(clock.serverNow) }}</span>',
      '          </div>',
      '          <div class="timer-control-stage" :class="{ danger: timerDanger }">',
      '            <div class="timer-control-label">{{ clock.levelLabel || "—" }} · 第 {{ clock.levelOrder || 0 }} / {{ clock.levelCount || 0 }} 级</div>',
      '            <div class="timer-control-time">{{ timerText }}</div>',
      '            <div class="timer-control-blinds">',
      '              <span class="text-gold">{{ currentBlindText }}</span>',
      '              <span class="muted" style="margin-left:18px">下一关：{{ nextBlindText }}</span>',
      '            </div>',
      '            <el-progress :percentage="timerProgress" :show-text="false" :stroke-width="10"></el-progress>',
      '          </div>',
      '          <div class="timer-control-buttons no-print">',
      '            <el-button v-if="isIdle" type="primary" size="medium" icon="el-icon-video-play" :disabled="activeCount < 2 || isFinished" @click="startTimer">开始比赛</el-button>',
      '            <el-button v-if="isPaused" type="primary" size="medium" icon="el-icon-video-play" @click="resumeTimer">继续计时</el-button>',
      '            <el-button v-if="canPause" type="warning" size="medium" icon="el-icon-video-pause" @click="pauseTimer">暂停</el-button>',
      '            <el-button icon="el-icon-d-arrow-left" :disabled="!timerStarted || isTimerFinished" @click="previousLevel">上一关</el-button>',
      '            <el-button icon="el-icon-d-arrow-right" :disabled="!timerStarted || isTimerFinished" @click="nextLevel">下一关</el-button>',
      '            <el-button icon="el-icon-plus" :disabled="!canAdjustTime" @click="addMinute">+1 分钟</el-button>',
      '            <el-button icon="el-icon-minus" :disabled="!canAdjustTime" @click="minusMinute">−1 分钟</el-button>',
      '            <el-button icon="el-icon-refresh-left" :disabled="!canResetTimer || isFinished" @click="resetTimer">重置</el-button>',
      '          </div>',
      '          <div class="timer-control-switches">',
      '            <span class="muted small">自动进入下一关</span>',
      '            <el-switch v-model="autoAdvance" :disabled="isFinished || timerBusy"></el-switch>',
      '            <el-button v-if="canCloseRegistration" type="text" @click="closeRegistration">截止报名</el-button>',
      '            <el-button type="text" @click="goClock">打开大屏</el-button>',
      '          </div>',
      '        </div>',
      '',
      '        <div class="panel">',
      '          <div class="panel-header">',
      '            <div class="panel-title">级别进度</div>',
      '            <span class="muted small">{{ levels.length }} 个级别</span>',
      '          </div>',
      '          <el-table :data="levels" size="small" stripe :row-class-name="levelRowClass">',
      '            <el-table-column prop="levelOrder" label="#" width="55" align="center"></el-table-column>',
      '            <el-table-column prop="label" label="级别" min-width="120"></el-table-column>',
      '            <el-table-column label="盲注" min-width="150">',
      '              <template slot-scope="scope">{{ levelBlindText(scope.row) }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="时长" width="110" align="right">',
      '              <template slot-scope="scope">{{ secondsToLabel(scope.row.durationSeconds) }}</template>',
      '            </el-table-column>',
      '            <el-table-column label="状态" width="90" align="center">',
      '              <template slot-scope="scope"><el-tag v-if="clock.levelId === scope.row.id" size="mini" type="success">当前</el-tag></template>',
      '            </el-table-column>',
      '          </el-table>',
      '        </div>',
      '      </el-tab-pane>',
      '    </el-tabs>',
      '  </template>',
      '',
      '  <!-- 报名 -->',
      '  <el-dialog title="选手报名" :visible.sync="entryDialog" width="520px" append-to-body :close-on-click-modal="false">',
      '    <el-form label-width="90px" size="small">',
      '      <el-form-item label="玩家来源">',
      '        <el-radio-group v-model="entryForm.mode">',
      '          <el-radio-button label="existing">常客玩家</el-radio-button>',
      '          <el-radio-button label="new">新玩家</el-radio-button>',
      '        </el-radio-group>',
      '      </el-form-item>',
      '      <template v-if="entryForm.mode === \'existing\'">',
      '        <el-form-item label="选择玩家">',
      '          <el-select v-model="entryForm.playerId" filterable style="width:100%" placeholder="搜索玩家">',
      '            <el-option v-for="player in players" :key="player.id"',
      '              :label="player.name + (player.phone ? \' · \' + player.phone : \'\')" :value="player.id">',
      '            </el-option>',
      '          </el-select>',
      '          <div class="muted small mt-4" v-if="entryForm.playerId">',
      '            历史报名 {{ playerPriorCount(entryForm.playerId) }} 次；再报名受最大次数限制',
      '          </div>',
      '        </el-form-item>',
      '      </template>',
      '      <template v-else>',
      '        <el-form-item label="玩家姓名">',
      '          <el-input v-model="entryForm.name" maxlength="30" placeholder="新玩家姓名或昵称"></el-input>',
      '        </el-form-item>',
      '        <el-form-item label="电话">',
      '          <el-input v-model="entryForm.phone" maxlength="30" placeholder="可选"></el-input>',
      '        </el-form-item>',
      '      </template>',
      '      <el-form-item label="已收费用">',
      '        <el-switch v-model="entryForm.paid" active-text="已收" inactive-text="挂账"></el-switch>',
      '      </el-form-item>',
      '      <el-form-item label="备注">',
      '        <el-input v-model="entryForm.note" maxlength="100" placeholder="可选"></el-input>',
      '      </el-form-item>',
      '      <el-alert type="info" :closable="false" show-icon',
      '        :title="\'报名合计 \' + money(registrationCostCents) + \'（买入 \' + money(tournament.buyInCents) + \' + 服务费 \' + money(tournament.feeCents) + \' + 赏金 \' + money(tournament.bountyCents) + \'）\'"></el-alert>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="entryDialog = false">取消</el-button>',
      '      <el-button type="primary" :loading="entrySaving" @click="submitRegister">确认报名</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <!-- 编辑赛事 -->',
      '  <el-dialog title="编辑赛事" :visible.sync="editDialog" width="820px" append-to-body :close-on-click-modal="false">',
      '    <el-form label-width="120px" size="small">',
      '      <div class="form-grid-2">',
      '        <el-form-item label="赛事名称" required>',
      '          <el-input v-model="editForm.name" maxlength="60"></el-input>',
      '        </el-form-item>',
      '        <el-form-item label="货币符号">',
      '          <el-input v-model="editForm.currencySymbol" maxlength="4"></el-input>',
      '        </el-form-item>',
      '        <el-form-item label="盲注模板">',
      '          <el-select v-model="editForm.structureId" style="width:100%" :disabled="entries.length > 0">',
      '            <el-option v-for="structure in structures" :key="structure.structure.id" :label="structure.structure.name" :value="structure.structure.id"></el-option>',
      '          </el-select>',
      '          <div class="muted small mt-4" v-if="entries.length > 0">已有报名，不能更换盲注模板</div>',
      '        </el-form-item>',
      '        <el-form-item label="奖励模板">',
      '          <el-select v-model="editForm.payoutTemplateId" style="width:100%" clearable placeholder="不选择则默认冠军通吃">',
      '            <el-option v-for="template in payoutTemplates" :key="template.template.id" :label="template.template.name" :value="template.template.id"></el-option>',
      '          </el-select>',
      '        </el-form-item>',
      '        <el-form-item label="买入（元）">',
      '          <el-input-number v-model="editForm.buyInYuan" :min="0" :precision="2" :step="50" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="服务费（元）">',
      '          <el-input-number v-model="editForm.feeYuan" :min="0" :precision="2" :step="10" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="赏金（元）">',
      '          <el-input-number v-model="editForm.bountyYuan" :min="0" :precision="2" :step="10" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="Add-on（元）">',
      '          <el-input-number v-model="editForm.addOnYuan" :min="0" :precision="2" :step="10" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="Add-on 筹码">',
      '          <el-input-number v-model="editForm.addOnChips" :min="0" :step="1000" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="起始筹码">',
      '          <el-input-number v-model="editForm.startingStack" :min="1" :step="1000" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="桌数">',
      '          <el-input-number v-model="editForm.tableCount" :min="1" :max="50" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="每桌座位">',
      '          <el-input-number v-model="editForm.seatsPerTable" :min="2" :max="10" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="迟到报名截止">',
      '          <el-input-number v-model="editForm.lateEntryUntilLevel" :min="1" :max="999" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="最多再报名">',
      '          <el-input-number v-model="editForm.maxReentries" :min="0" :max="99" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="重买截止">',
      '          <el-input-number v-model="editForm.rebuyUntilLevel" :min="1" :max="999" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '        <el-form-item label="Add-on 截止">',
      '          <el-input-number v-model="editForm.addonUntilLevel" :min="1" :max="999" controls-position="right" style="width:100%"></el-input-number>',
      '        </el-form-item>',
      '      </div>',
      '      <el-form-item label="备注">',
      '        <el-input v-model="editForm.note" type="textarea" :rows="2" maxlength="200"></el-input>',
      '      </el-form-item>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="editDialog = false">取消</el-button>',
      '      <el-button type="primary" :loading="editSaving" @click="submitEdit">保存</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <!-- 编辑级别 -->',
      '  <el-dialog title="编辑盲注级别" :visible.sync="levelsDialog" width="980px" top="5vh" append-to-body :close-on-click-modal="false">',
      '    <el-table :data="levelForm.levels" size="small" max-height="56vh">',
      '      <el-table-column label="#" width="44" align="center">',
      '        <template slot-scope="scope"><span class="muted">{{ scope.$index + 1 }}</span></template>',
      '      </el-table-column>',
      '      <el-table-column label="休息" width="64" align="center">',
      '        <template slot-scope="scope"><el-switch v-model="scope.row.isBreak"></el-switch></template>',
      '      </el-table-column>',
      '      <el-table-column label="小盲" width="112">',
      '        <template slot-scope="scope"><el-input-number v-model="scope.row.smallBlind" :min="0" :step="25" :disabled="scope.row.isBreak" controls-position="right"></el-input-number></template>',
      '      </el-table-column>',
      '      <el-table-column label="大盲" width="112">',
      '        <template slot-scope="scope"><el-input-number v-model="scope.row.bigBlind" :min="0" :step="50" :disabled="scope.row.isBreak" controls-position="right"></el-input-number></template>',
      '      </el-table-column>',
      '      <el-table-column label="Ante" width="112">',
      '        <template slot-scope="scope"><el-input-number v-model="scope.row.ante" :min="0" :step="25" :disabled="scope.row.isBreak" controls-position="right"></el-input-number></template>',
      '      </el-table-column>',
      '      <el-table-column label="时长(分钟)" width="126">',
      '        <template slot-scope="scope"><el-input-number v-model="scope.row.durationMinutes" :min="1" :step="1" :precision="0" controls-position="right"></el-input-number></template>',
      '      </el-table-column>',
      '      <el-table-column label="标签" min-width="120">',
      '        <template slot-scope="scope"><el-input v-model="scope.row.label" maxlength="30" placeholder="可选"></el-input></template>',
      '      </el-table-column>',
      '      <el-table-column label="操作" width="130" align="center">',
      '        <template slot-scope="scope">',
      '          <el-button type="text" size="mini" icon="el-icon-arrow-up" :disabled="scope.$index === 0" @click="moveLevel(scope.$index, -1)"></el-button>',
      '          <el-button type="text" size="mini" icon="el-icon-arrow-down" :disabled="scope.$index === levelForm.levels.length - 1" @click="moveLevel(scope.$index, 1)"></el-button>',
      '          <el-button type="text" size="mini" class="text-red" icon="el-icon-delete" @click="removeLevel(scope.$index)"></el-button>',
      '        </template>',
      '      </el-table-column>',
      '    </el-table>',
      '    <div class="flex gap-8 mt-12">',
      '      <el-button size="small" icon="el-icon-plus" @click="addLevel">添加级别</el-button>',
      '      <el-button size="small" icon="el-icon-coffee-cup" @click="addLevelBreak">添加休息</el-button>',
      '    </div>',
      '    <span slot="footer">',
      '      <el-button @click="levelsDialog = false">取消</el-button>',
      '      <el-button type="primary" :loading="levelsSaving" @click="saveLevels">保存</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <!-- 重买 / Add-on -->',
      '  <el-dialog :title="chargeTitle" :visible.sync="chargeDialog" width="440px" append-to-body :close-on-click-modal="false">',
      '    <el-form label-width="90px" size="small" v-if="chargeEntry">',
      '      <el-form-item label="选手">',
      '        <span class="strong">{{ chargeEntry.playerName }}</span>',
      '        <span class="muted small"> · 当前 {{ fmtNumber(chargeEntry.chips) }} 筹码</span>',
      '      </el-form-item>',
      '      <el-form-item label="金额（元）">',
      '        <el-input-number v-model="chargeForm.amountYuan" :min="0" :precision="2" :step="50" controls-position="right" style="width:100%"></el-input-number>',
      '      </el-form-item>',
      '      <el-form-item label="已收费用">',
      '        <el-switch v-model="chargeForm.paid" active-text="已收" inactive-text="挂账"></el-switch>',
      '      </el-form-item>',
      '      <el-form-item label="备注">',
      '        <el-input v-model="chargeForm.note" maxlength="100" placeholder="可选"></el-input>',
      '      </el-form-item>',
      '      <el-alert type="info" :closable="false" show-icon',
      '        :title="\'将增加 \' + fmtNumber(chargeChips) + \' 筹码\' + (chargeEntry.addonCount > 0 ? \'（Add-on 已购买）\' : \'\')"></el-alert>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="chargeDialog = false">取消</el-button>',
      '      <el-button type="primary" :loading="chargeSaving" @click="submitCharge">确认</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <!-- 淘汰 -->',
      '  <el-dialog title="淘汰选手" :visible.sync="eliminateDialog" width="520px" append-to-body :close-on-click-modal="false">',
      '    <el-form label-width="100px" size="small" v-if="eliminateTarget">',
      '      <el-form-item label="被淘汰">',
      '        <span class="strong">{{ eliminateTarget.playerName }}</span>',
      '        <span class="muted small"> · 当前赏金 {{ money(eliminateTarget.bountyCents) }}</span>',
      '      </el-form-item>',
      '      <el-form-item label="淘汰者">',
      '        <el-select v-model="eliminateForm.eliminatorEntryId" clearable style="width:100%" placeholder="无赏金时可留空">',
      '          <el-option v-for="entry in eliminatorOptions" :key="entry.id"',
      '            :label="entry.playerName + \' · \' + fmtNumber(entry.chips) + \' 筹码\'" :value="entry.id"></el-option>',
      '        </el-select>',
      '      </el-form-item>',
      '      <el-form-item label="赏金方式">',
      '        <el-radio-group v-model="eliminateForm.bountyType">',
      '          <el-radio-button label="STANDARD">标准赏金</el-radio-button>',
      '          <el-radio-button label="PROGRESSIVE">渐进赏金</el-radio-button>',
      '        </el-radio-group>',
      '      </el-form-item>',
      '      <el-alert type="info" :closable="false" show-icon',
      '        :title="\'立即发放 \' + money(eliminateImmediateCents) + \'，带入淘汰者赏金 \' + money(eliminateCarriedCents)"></el-alert>',
      '      <div class="muted small mt-12" v-if="activeCount <= 2">淘汰后仅剩 1 名在场选手，请前往「奖励与结算」结束赛事。</div>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="eliminateDialog = false">取消</el-button>',
      '      <el-button type="danger" :loading="eliminateSaving" @click="submitEliminate">确认淘汰</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <!-- 手动记账 -->',
      '  <el-dialog title="新增记账" :visible.sync="ledgerDialog" width="480px" append-to-body :close-on-click-modal="false">',
      '    <el-form label-width="100px" size="small">',
      '      <el-form-item label="记账类型">',
      '        <el-select v-model="ledgerForm.category" style="width:100%">',
      '          <el-option label="服务费" value="FEE"></el-option>',
      '          <el-option label="餐费" value="FOOD"></el-option>',
      '          <el-option label="退款" value="REFUND"></el-option>',
      '        </el-select>',
      '      </el-form-item>',
      '      <el-form-item label="关联报名">',
      '        <el-select v-model="ledgerForm.entryId" clearable filterable style="width:100%" placeholder="可选，用于归属玩家">',
      '          <el-option v-for="entry in entries" :key="entry.id"',
      '            :label="\'#\' + entry.entryNo + \' \' + entry.playerName + \'（\' + statusText(entry.status) + \'）\'" :value="entry.id"></el-option>',
      '        </el-select>',
      '      </el-form-item>',
      '      <el-form-item label="金额（元）">',
      '        <el-input-number v-model="ledgerForm.amountYuan" :min="0" :precision="2" :step="10" controls-position="right" style="width:100%"></el-input-number>',
      '      </el-form-item>',
      '      <el-form-item label="已收费用">',
      '        <el-switch v-model="ledgerForm.paid" active-text="已收" inactive-text="挂账"></el-switch>',
      '      </el-form-item>',
      '      <el-form-item label="备注">',
      '        <el-input v-model="ledgerForm.note" maxlength="100" placeholder="可选"></el-input>',
      '      </el-form-item>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="ledgerDialog = false">取消</el-button>',
      '      <el-button type="primary" :loading="ledgerSaving" @click="submitLedger">保存</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <!-- 抽签 -->',
      '  <el-dialog title="抽签分桌" :visible.sync="drawDialog" width="440px" append-to-body :close-on-click-modal="false">',
      '    <el-form label-width="100px" size="small">',
      '      <el-form-item label="桌数">',
      '        <el-input-number v-model="drawForm.tableCount" :min="1" :max="50" controls-position="right" style="width:100%"></el-input-number>',
      '      </el-form-item>',
      '      <el-form-item label="每桌座位">',
      '        <el-input-number v-model="drawForm.seatsPerTable" :min="2" :max="10" controls-position="right" style="width:100%"></el-input-number>',
      '      </el-form-item>',
      '      <el-alert type="info" :closable="false" show-icon',
      '        :title="\'在场 \' + activeCount + \' 人 · 座位容量 \' + drawCapacity + \' 人\'"></el-alert>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="drawDialog = false">取消</el-button>',
      '      <el-button type="primary" :loading="drawSaving" @click="submitDraw">开始抽签</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <!-- 移动座位 -->',
      '  <el-dialog title="调整座位" :visible.sync="moveDialog" width="420px" append-to-body :close-on-click-modal="false">',
      '    <el-form label-width="90px" size="small">',
      '      <el-form-item label="选手">',
      '        <span class="strong">{{ moveForm.playerName }}</span>',
      '      </el-form-item>',
      '      <el-form-item label="桌号">',
      '        <el-input-number v-model="moveForm.tableNo" :min="1" :max="(seating.tableCount || tournament.tableCount)" controls-position="right" style="width:100%"></el-input-number>',
      '      </el-form-item>',
      '      <el-form-item label="座位号">',
      '        <el-input-number v-model="moveForm.seatNo" :min="1" :max="(seating.seatsPerTable || tournament.seatsPerTable)" controls-position="right" style="width:100%"></el-input-number>',
      '      </el-form-item>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="moveDialog = false">取消</el-button>',
      '      <el-button type="primary" :loading="moveSaving" @click="submitMove">保存</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <!-- 结束赛事 -->',
      '  <el-dialog title="结束赛事并结算" :visible.sync="finalizeDialog" width="780px" top="5vh" append-to-body :close-on-click-modal="false">',
      '    <el-alert type="warning" :closable="false" show-icon',
      '      title="结束赛事会锁定名次、发放全部奖金与剩余赏金，并禁止后续修改，操作不可撤销。"></el-alert>',
      '    <div class="section-title mt-18">在场选手名次（第 1 名为冠军）</div>',
      '    <div class="finish-order" v-if="finishOrder.length">',
      '      <div class="finish-order-row" v-for="(item, index) in finishOrder" :key="item.id">',
      '        <span class="rank" :class="{ champion: index === 0 }">{{ index + 1 }}</span>',
      '        <span class="name">{{ item.name }}</span>',
      '        <span class="muted small">{{ fmtNumber(item.chips) }} 筹码</span>',
      '        <span class="actions">',
      '          <el-button type="text" size="mini" icon="el-icon-arrow-up" :disabled="index === 0" @click="moveFinish(index, -1)"></el-button>',
      '          <el-button type="text" size="mini" icon="el-icon-arrow-down" :disabled="index === finishOrder.length - 1" @click="moveFinish(index, 1)"></el-button>',
      '        </span>',
      '      </div>',
      '    </div>',
      '    <div class="muted small" v-else>没有在场选手，将按历史淘汰顺序结算。</div>',
      '    <div class="divider-soft"></div>',
      '    <div class="flex-between">',
      '      <div>',
      '        <div class="strong">自定义奖金分配</div>',
      '        <div class="muted small mt-4">关闭则按奖励模板自动分配；开启后每个名次金额合计必须等于奖池。</div>',
      '      </div>',
      '      <el-switch v-model="useCustomPayouts"></el-switch>',
      '    </div>',
      '    <template v-if="useCustomPayouts">',
      '      <el-table :data="customPayouts" size="small" class="mt-12" max-height="300">',
      '        <el-table-column label="名次" width="140">',
      '          <template slot-scope="scope"><span class="text-gold">{{ payoutRankLabel(scope.row.rank) }}</span></template>',
      '        </el-table-column>',
      '        <el-table-column label="获得者" min-width="130">',
      '          <template slot-scope="scope">{{ payoutRankPlayer(scope.row.rank) }}</template>',
      '        </el-table-column>',
      '        <el-table-column label="金额（元）" width="170">',
      '          <template slot-scope="scope">',
      '            <el-input-number v-model="scope.row.amountYuan" :min="0" :precision="2" :step="50" controls-position="right" style="width:100%"></el-input-number>',
      '          </template>',
      '        </el-table-column>',
      '        <el-table-column label="操作" width="70" align="center">',
      '          <template slot-scope="scope">',
      '            <el-button type="text" size="mini" class="text-red" icon="el-icon-delete" @click="removeCustomPayout(scope.$index)"></el-button>',
      '          </template>',
      '        </el-table-column>',
      '      </el-table>',
      '      <div class="flex-between mt-12">',
      '        <el-button size="small" icon="el-icon-plus" @click="addCustomPayout">添加名次</el-button>',
      '        <span class="small">',
      '          合计 <span class="text-gold">{{ money(customPayoutSum) }}</span>',
      '          / 奖池 {{ money(ledger.prizePoolCents) }}',
      '          <span v-if="customPayoutDiff !== 0" class="text-red">（差额 {{ money(customPayoutDiff) }}）</span>',
      '          <span v-else class="text-green">（已平衡）</span>',
      '        </span>',
      '      </div>',
      '    </template>',
      '    <div class="muted small mt-12">',
      '      在场选手剩余赏金合计 {{ money(activeBountyTotal) }}，结算时会作为赏金收入发放给对应选手。',
      '    </div>',
      '    <span slot="footer">',
      '      <el-button @click="finalizeDialog = false">取消</el-button>',
      '      <el-button type="danger" :loading="finalizeSaving" :disabled="useCustomPayouts && !customPayoutBalanced" @click="submitFinalize">确认结束赛事</el-button>',
      '    </span>',
      '  </el-dialog>',
      '',
      '  <!-- 自助报名二维码 -->',
      '  <el-dialog title="扫码自助报名" :visible.sync="joinDialog" width="400px" append-to-body>',
      '    <div class="qr-dialog">',
      '      <div class="qr-event-name">{{ tournament ? tournament.name : "" }}</div>',
      '      <div class="qr-box" ref="joinQrBox"></div>',
      '      <div v-if="joinQrError" class="text-red small">{{ joinQrError }}</div>',
      '      <div class="qr-url">{{ joinUrl || "正在生成链接…" }}</div>',
      '      <el-button size="small" icon="el-icon-document-copy" :disabled="!joinUrl" @click="copyJoinUrl">复制报名链接</el-button>',
      '      <div class="muted small mt-12">选手用手机扫码后填写姓名和电话，提交后需在“报名审核”中通过才会正式报名。</div>',
      '    </div>',
      '  </el-dialog>',
      '',
      '  <!-- 审核通过自助报名 -->',
      '  <el-dialog title="通过报名申请" :visible.sync="approveDialog" width="480px" append-to-body :close-on-click-modal="false">',
      '    <div v-if="approveTarget" class="approve-target">',
      '      <div class="approve-name">{{ approveTarget.name }}</div>',
      '      <div class="muted small">{{ approveTarget.phone || "未留电话" }}</div>',
      '      <div v-if="approveTarget.note" class="muted small">选手备注：{{ approveTarget.note }}</div>',
      '    </div>',
      '    <el-form label-width="88px" size="small">',
      '      <el-form-item label="报名费">',
      '        <el-switch v-model="approveForm.paid" active-text="已收" inactive-text="挂账"></el-switch>',
      '        <div class="muted small mt-4">选择“已收”会将该笔买入、服务费与赏金一并记为已收款；挂账可稍后在账目中补收。</div>',
      '      </el-form-item>',
      '      <el-form-item label="审核备注">',
      '        <el-input v-model="approveForm.note" maxlength="120" placeholder="可选，仅管理员可见"></el-input>',
      '      </el-form-item>',
      '    </el-form>',
      '    <span slot="footer">',
      '      <el-button @click="approveDialog = false">取消</el-button>',
      '      <el-button type="primary" :loading="approveSaving" @click="submitApprove">确认通过并报名</el-button>',
      '    </span>',
      '  </el-dialog>',
      '</div>'
    ].join('')
  };
})();
