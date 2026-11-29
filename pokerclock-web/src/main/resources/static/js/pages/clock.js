/* 大屏计时页：WebSocket 实时同步 + REST 轮询兜底 */
(function () {
  window.PokerPages = window.PokerPages || {};

  var ClockPage = {
    name: 'ClockPage',
    mixins: [Poker.uiMixin],
    data: function () {
      return {
        tournaments: [],
        selectedId: null,
        snapshot: null,
        loading: false,
        error: '',
        nowTick: Date.now(),
        serverOffset: 0,
        renderTimer: null,
        pollTimer: null,
        ws: null,
        wsState: 'off',
        reconnectAttempts: 0,
        reconnectTimer: null,
        heartbeatTimer: null,
        soundEnabled: localStorage.getItem('pokerclock_clock_sound') !== '0',
        voiceEnabled: localStorage.getItem('pokerclock_clock_voice') !== '0',
        actionBusy: '',
        initialized: false,
        lastLevelId: null,
        lastStatus: null,
        audioCtx: null,
        wakeLock: null,
        fsHandler: null,
        visibilityHandler: null
      };
    },
    computed: {
      isAdmin: function () {
        return !!(this.$root && this.$root.admin);
      },
      screenMode: function () {
        return !!(this.$route.meta && this.$route.meta.screen);
      },
      currency: function () {
        return this.snapshot && this.snapshot.currencySymbol
          ? this.snapshot.currencySymbol : (this.$root.currencySymbol || '¥');
      },
      timerStatus: function () {
        return this.snapshot ? (this.snapshot.timerStatus || 'IDLE') : 'IDLE';
      },
      timerStatusText: function () {
        return Poker.statusText(this.timerStatus);
      },
      timerTagType: function () {
        return Poker.statusType(this.timerStatus);
      },
      tournamentStatusText: function () {
        return this.snapshot ? Poker.statusText(this.snapshot.tournamentStatus) : '--';
      },
      activePlayers: function () {
        return this.snapshot ? this.snapshot.playersActive || 0 : 0;
      },
      blindText: function () {
        if (!this.snapshot) return '-- / --';
        if (this.snapshot.isBreak) return '休息';
        return Poker.fmtNumber(this.snapshot.smallBlind) + ' / ' + Poker.fmtNumber(this.snapshot.bigBlind);
      },
      anteText: function () {
        if (!this.snapshot) return '';
        if (this.snapshot.isBreak) return '当前为休息时间';
        return this.snapshot.ante && this.snapshot.ante > 0
          ? '前注 ' + Poker.fmtNumber(this.snapshot.ante) : '无前注';
      },
      levelCaption: function () {
        if (!this.snapshot) return '';
        if (this.snapshot.isBreak) {
          return (this.snapshot.levelLabel || '休息') + ' · 休息时间';
        }
        return '第 ' + (this.snapshot.levelOrder || 1) + ' 级 / 共 ' + (this.snapshot.levelCount || 0) + ' 级';
      },
      displayRemaining: function () {
        this.nowTick;
        var snap = this.snapshot;
        if (!snap) return 0;
        if (snap.timerStatus === 'IDLE') {
          return Math.max(0, Number(snap.durationSeconds || 0) * 1000);
        }
        if (snap.timerStatus === 'OVERTIME') return 0;
        var drift = snap.timerStatus === 'RUNNING'
          ? Math.max(0, (this.nowTick + this.serverOffset) - snap.serverNow) : 0;
        return Math.max(0, Number(snap.remainingMs || 0) - drift);
      },
      displayOvertime: function () {
        this.nowTick;
        var snap = this.snapshot;
        if (!snap || snap.timerStatus !== 'OVERTIME') return 0;
        var drift = Math.max(0, (this.nowTick + this.serverOffset) - snap.serverNow);
        return Number(snap.overtimeMs || 0) + drift;
      },
      timerText: function () {
        if (!this.snapshot) return '--:--';
        if (this.snapshot.timerStatus === 'FINISHED') return '00:00';
        if (this.snapshot.timerStatus === 'OVERTIME') {
          return '+' + Poker.fmtDuration(this.displayOvertime);
        }
        return Poker.fmtDuration(this.displayRemaining);
      },
      timerClass: function () {
        if (!this.snapshot) return '';
        if (this.snapshot.timerStatus === 'PAUSED') return 'paused';
        if (this.snapshot.timerStatus === 'OVERTIME') return 'overtime';
        if (this.snapshot.timerStatus === 'IDLE' || this.snapshot.timerStatus === 'FINISHED') return 'idle';
        return '';
      },
      progressPct: function () {
        this.nowTick;
        var snap = this.snapshot;
        if (!snap) return 0;
        var duration = Number(snap.durationSeconds || 0) * 1000;
        if (duration <= 0) return 0;
        if (snap.timerStatus === 'OVERTIME') return 100;
        if (snap.timerStatus === 'IDLE' || snap.timerStatus === 'FINISHED') return 0;
        var elapsed = duration - this.displayRemaining;
        return Math.max(0, Math.min(100, elapsed / duration * 100));
      },
      progressDanger: function () {
        return this.timerStatus === 'RUNNING' && this.displayRemaining > 0 && this.displayRemaining <= 60000;
      },
      nextBlindText: function () {
        if (!this.snapshot) return '--';
        var next = this.snapshot.nextLevel;
        if (!next) return '已是最后一关';
        if (next.isBreak) return next.label || '休息';
        var text = Poker.fmtNumber(next.smallBlind) + ' / ' + Poker.fmtNumber(next.bigBlind);
        if (next.ante && next.ante > 0) text += ' · 前注 ' + Poker.fmtNumber(next.ante);
        return text;
      },
      payoutRows: function () {
        var rows = this.snapshot && this.snapshot.payouts ? this.snapshot.payouts : [];
        var self = this;
        return rows.map(function (row) {
          return {
            rank: row.rank,
            rankLabel: self.rankLabel(row.rank),
            percentage: row.percentage,
            amountCents: row.amountCents
          };
        });
      },
      clockEvents: function () {
        return this.snapshot && this.snapshot.recentEvents ? this.snapshot.recentEvents.slice(0, 5) : [];
      },
      wsStateText: function () {
        return {
          live: '实时同步',
          connecting: '连接中…',
          reconnecting: '重连中…',
          polling: '轮询同步',
          off: '未连接'
        }[this.wsState] || '未连接';
      },
      wsStateClass: function () {
        return {
          live: this.wsState === 'live',
          reconnecting: this.wsState === 'reconnecting' || this.wsState === 'connecting'
        };
      },
      currentTimeText: function () {
        var date = new Date(this.nowTick);
        return Poker.fmtTime(date.getTime());
      },
      finished: function () {
        return this.timerStatus === 'FINISHED';
      },
      paused: function () {
        return this.timerStatus === 'PAUSED';
      },
      canPause: function () {
        return this.timerStatus === 'RUNNING' || this.timerStatus === 'OVERTIME';
      }
    },
    watch: {
      '$route.params.id': function (value) {
        var id = value ? Number(value) : null;
        if (id && id !== this.selectedId) {
          this.selectTournament(id, true);
        } else if (!id && this.tournaments.length) {
          this.selectTournament(this.tournaments[0].id, true);
        }
      },
      soundEnabled: function (value) {
        localStorage.setItem('pokerclock_clock_sound', value ? '1' : '0');
      },
      voiceEnabled: function (value) {
        localStorage.setItem('pokerclock_clock_voice', value ? '1' : '0');
      }
    },
    mounted: function () {
      var self = this;
      this.nowTick = Date.now();
      this.renderTimer = window.setInterval(function () {
        self.nowTick = Date.now();
      }, 250);
      this.pollTimer = window.setInterval(function () {
        if (self.selectedId && self.wsState !== 'live') {
          self.loadSnapshot();
        }
      }, 5000);
      this.visibilityHandler = function () {
        if (document.visibilityState === 'visible') {
          if (self.selectedId) self.loadSnapshot();
          if (self.wsState !== 'live') self.connectWs();
          if (self.wakeLock && self.wakeLock.released) self.requestWakeLock();
        }
      };
      document.addEventListener('visibilitychange', this.visibilityHandler);
      this.fsHandler = function () {
        if (!document.fullscreenElement && self.$root) {
          self.$root.cinema = false;
        }
      };
      document.addEventListener('fullscreenchange', this.fsHandler);
      this.loadTournaments(true);
    },
    beforeDestroy: function () {
      window.clearInterval(this.renderTimer);
      window.clearInterval(this.pollTimer);
      window.clearTimeout(this.reconnectTimer);
      this.stopHeartbeat();
      this.disconnectWs();
      document.removeEventListener('visibilitychange', this.visibilityHandler);
      document.removeEventListener('fullscreenchange', this.fsHandler);
      if (this.wakeLock && this.wakeLock.release) {
        this.wakeLock.release().catch(function () { });
      }
      if (this.audioCtx && this.audioCtx.close) {
        this.audioCtx.close().catch(function () { });
      }
    },
    methods: {
      loadTournaments: function (initial) {
        var self = this;
        PokerApi.public.tournaments().then(function (list) {
          self.tournaments = list || [];
          var routeId = self.$route.params.id ? Number(self.$route.params.id) : null;
          if (routeId) {
            self.selectTournament(routeId, initial);
            return;
          }
          var preferred = null;
          for (var i = 0; i < self.tournaments.length; i++) {
            if (self.tournaments[i].status === 'RUNNING') {
              preferred = self.tournaments[i];
              break;
            }
          }
          if (!preferred && self.tournaments.length) preferred = self.tournaments[0];
          if (preferred) {
            self.selectTournament(preferred.id, initial);
          } else if (self.selectedId) {
            self.loadSnapshot();
          }
        }).catch(function (error) {
          self.error = Poker.errorMessage(error);
        });
      },
      tournamentLabel: function (item) {
        return item.name + ' · ' + Poker.statusText(item.status);
      },
      selectTournament: function (id, skipRoute) {
        id = Number(id);
        if (!id) return;
        if (this.selectedId !== id) {
          this.snapshot = null;
          this.initialized = false;
          this.lastLevelId = null;
          this.lastStatus = null;
        }
        this.selectedId = id;
        if (!skipRoute) {
          var target = (this.screenMode ? '/screen/' : '/clock/') + id;
          if (this.$route.fullPath !== target) {
            this.$router.replace(target).catch(function () { });
          }
        }
        this.loadSnapshot();
        this.connectWs();
      },
      loadSnapshot: function () {
        var self = this;
        var id = this.selectedId;
        if (!id) return;
        this.loading = !this.snapshot;
        PokerApi.public.clock(id).then(function (snapshot) {
          if (self.selectedId !== id) return;
          self.applySnapshot(snapshot);
          self.loading = false;
        }).catch(function (error) {
          if (self.selectedId !== id) return;
          self.loading = false;
          self.error = Poker.errorMessage(error);
        });
      },
      applySnapshot: function (snapshot) {
        if (!snapshot || !snapshot.tournamentId) return;
        var previousLevel = this.lastLevelId;
        var previousStatus = this.lastStatus;
        this.snapshot = snapshot;
        this.serverOffset = Number(snapshot.serverNow || Date.now()) - Date.now();
        this.error = '';
        if (!this.initialized) {
          this.initialized = true;
          this.lastLevelId = snapshot.levelId;
          this.lastStatus = snapshot.timerStatus;
          return;
        }
        if (snapshot.levelId && previousLevel && snapshot.levelId !== previousLevel) {
          this.notifyLevel(snapshot);
        } else if (snapshot.timerStatus === 'OVERTIME' && previousStatus !== 'OVERTIME') {
          this.beep();
          this.speak('进入加时赛');
        }
        this.lastLevelId = snapshot.levelId;
        this.lastStatus = snapshot.timerStatus;
      },
      notifyLevel: function (snapshot) {
        this.beep();
        if (snapshot.isBreak) {
          this.speak('休息时间，' + (snapshot.levelLabel || ''));
        } else {
          var text = '第' + snapshot.levelOrder + '级，盲注' + snapshot.smallBlind + '，' + snapshot.bigBlind;
          if (snapshot.ante > 0) text += '，前注' + snapshot.ante;
          this.speak(text);
        }
      },
      beep: function () {
        if (!this.soundEnabled) return;
        try {
          var Ctx = window.AudioContext || window.webkitAudioContext;
          if (!Ctx) return;
          if (!this.audioCtx) this.audioCtx = new Ctx();
          var ctx = this.audioCtx;
          if (ctx.state === 'suspended') ctx.resume();
          var now = ctx.currentTime;
          [880, 1180].forEach(function (freq, index) {
            var osc = ctx.createOscillator();
            var gain = ctx.createGain();
            osc.type = 'sine';
            osc.frequency.value = freq;
            gain.gain.setValueAtTime(0.0001, now + index * 0.18);
            gain.gain.exponentialRampToValueAtTime(0.18, now + index * 0.18 + 0.02);
            gain.gain.exponentialRampToValueAtTime(0.0001, now + index * 0.18 + 0.16);
            osc.connect(gain);
            gain.connect(ctx.destination);
            osc.start(now + index * 0.18);
            osc.stop(now + index * 0.18 + 0.2);
          });
        } catch (e) { /* 忽略浏览器音频限制 */ }
      },
      speak: function (text) {
        if (!this.voiceEnabled || !window.speechSynthesis || !text) return;
        try {
          window.speechSynthesis.cancel();
          var utterance = new SpeechSynthesisUtterance(text);
          utterance.lang = 'zh-CN';
          utterance.rate = 0.92;
          utterance.pitch = 1;
          window.speechSynthesis.speak(utterance);
        } catch (e) { /* 忽略语音合成限制 */ }
      },
      connectWs: function () {
        this.disconnectWs();
        var self = this;
        var id = this.selectedId;
        if (!id) {
          this.wsState = 'off';
          return;
        }
        if (!window.WebSocket) {
          this.wsState = 'polling';
          return;
        }
        var protocol = window.location.protocol === 'https:' ? 'wss:' : 'ws:';
        var ws;
        try {
          ws = new WebSocket(protocol + '//' + window.location.host + '/ws/clock?tournamentId=' + id);
        } catch (e) {
          this.wsState = 'polling';
          return;
        }
        this.ws = ws;
        this.wsState = 'connecting';
        ws.onopen = function () {
          if (self.ws !== ws) return;
          self.wsState = 'live';
          self.reconnectAttempts = 0;
          self.startHeartbeat();
        };
        ws.onmessage = function (event) {
          if (self.ws !== ws) return;
          var data;
          try {
            data = JSON.parse(event.data);
          } catch (e) {
            return;
          }
          if (!data) return;
          if (data.type === 'pong') return;
          if (data.type === 'error') {
            self.error = data.message || '计时数据不可用';
            return;
          }
          if (data.tournamentId) {
            self.applySnapshot(data);
          }
        };
        ws.onclose = function () {
          if (self.ws !== ws) return;
          self.ws = null;
          self.stopHeartbeat();
          self.scheduleReconnect();
        };
        ws.onerror = function () {
          try { ws.close(); } catch (e) { /* noop */ }
        };
      },
      disconnectWs: function () {
        if (this.ws) {
          var ws = this.ws;
          this.ws = null;
          try { ws.close(); } catch (e) { /* noop */ }
        }
      },
      scheduleReconnect: function () {
        var self = this;
        if (!this.selectedId) return;
        this.wsState = 'reconnecting';
        this.reconnectAttempts += 1;
        var delay = Math.min(15000, 800 * Math.pow(1.7, Math.min(this.reconnectAttempts, 6)));
        window.clearTimeout(this.reconnectTimer);
        this.reconnectTimer = window.setTimeout(function () {
          self.connectWs();
        }, delay);
      },
      startHeartbeat: function () {
        var self = this;
        this.stopHeartbeat();
        this.heartbeatTimer = window.setInterval(function () {
          if (self.ws && self.ws.readyState === 1) {
            try {
              self.ws.send(JSON.stringify({ type: 'ping' }));
            } catch (e) { /* noop */ }
          }
        }, 25000);
      },
      stopHeartbeat: function () {
        window.clearInterval(this.heartbeatTimer);
        this.heartbeatTimer = null;
      },
      timerAction: function (action, extra, message) {
        if (!this.isAdmin) {
          window.PokerOpenLogin(this.$route.fullPath);
          return;
        }
        if (this.actionBusy) return;
        var self = this;
        var id = this.selectedId;
        var payload = Object.assign({ expectedVersion: this.snapshot ? this.snapshot.version : null }, extra || {});
        this.actionBusy = action;
        PokerApi.post('/api/tournaments/' + id + '/timer/' + action, payload).then(function (snapshot) {
          self.applySnapshot(snapshot);
          if (message) self.$message.success(message);
          if (action === 'start') self.loadTournaments(false);
        }).catch(function (error) {
          if (error.status === 409) {
            self.$message.warning('计时器已被其他操作更新，已刷新最新状态');
            self.loadSnapshot();
          } else {
            self.$message.error(Poker.errorMessage(error));
          }
        }).finally(function () {
          self.actionBusy = '';
        });
      },
      startOrResume: function () {
        if (this.timerStatus === 'PAUSED') {
          this.timerAction('resume', {}, '比赛继续');
        } else {
          this.timerAction('start', {}, '比赛开始');
        }
      },
      pause: function () {
        this.timerAction('pause', {}, '计时已暂停');
      },
      previousLevel: function () {
        this.timerAction('previous', {}, '已返回上一级别');
      },
      nextLevel: function () {
        this.timerAction('next', {}, '已进入下一级别');
      },
      addTime: function (seconds) {
        this.timerAction('add-time', { seconds: seconds }, seconds > 0 ? '已加时 ' + seconds + ' 秒' : '已减时 ' + (-seconds) + ' 秒');
      },
      resetTimer: function () {
        var self = this;
        this.$confirm('确定重置计时？将回到第一级别，且该操作不可撤销。', '重置计时', {
          type: 'warning',
          confirmButtonText: '重置',
          cancelButtonText: '取消'
        }).then(function () {
          self.timerAction('reset', {}, '计时已重置');
        }).catch(function () { });
      },
      autoAdvanceChanged: function (value) {
        this.timerAction('auto-advance', { enabled: value });
        if (this.snapshot) this.snapshot.autoAdvance = value;
      },
      closeRegistration: function () {
        var self = this;
        this.$confirm('关闭报名后将不能再新增报名，确定继续？', '关闭报名', {
          type: 'warning', confirmButtonText: '关闭报名', cancelButtonText: '取消'
        }).then(function () {
          self.actionBusy = 'close';
          PokerApi.post('/api/tournaments/' + self.selectedId + '/close-registration').then(function () {
            self.$message.success('报名已关闭');
            self.loadSnapshot();
            self.loadTournaments(false);
          }).catch(function (error) {
            self.$message.error(Poker.errorMessage(error));
          }).finally(function () {
            self.actionBusy = '';
          });
        }).catch(function () { });
      },
      goManage: function () {
        if (this.selectedId) this.$router.push('/tournaments/' + this.selectedId).catch(function () { });
      },
      openScreen: function () {
        if (!this.selectedId) return;
        var url = window.location.origin + window.location.pathname + '#/screen/' + this.selectedId;
        window.open(url, '_blank');
      },
      openLogin: function () {
        window.PokerOpenLogin(this.$route.fullPath);
      },
      enterCinema: function () {
        if (this.$root) this.$root.cinema = true;
        this.requestWakeLock();
        var element = document.documentElement;
        if (element.requestFullscreen) {
          var promise = element.requestFullscreen();
          if (promise && promise.catch) {
            promise.catch(function () { });
          }
        }
      },
      requestWakeLock: function () {
        var self = this;
        if (!navigator.wakeLock || this.wakeLock) return;
        navigator.wakeLock.request('screen').then(function (lock) {
          self.wakeLock = lock;
          lock.addEventListener('release', function () {
            self.wakeLock = null;
          });
        }).catch(function () { });
      },
      rankLabel: function (rank) {
        if (rank === 1) return '冠军';
        if (rank === 2) return '亚军';
        if (rank === 3) return '季军';
        return '第 ' + rank + ' 名';
      }
    },
    template: [
      '<div class="clock-page" :class="{ \'clock-screen-mode\': screenMode }">',
      '  <div class="clock-toolbar" v-if="!screenMode">',
      '    <div class="left">',
      '      <el-select v-model="selectedId" class="clock-tournament-select" filterable placeholder="选择赛事" @change="selectTournament">',
      '        <el-option v-for="item in tournaments" :key="item.id" :label="tournamentLabel(item)" :value="item.id"></el-option>',
      '      </el-select>',
      '      <el-button icon="el-icon-refresh" size="small" @click="loadSnapshot" :loading="loading">刷新</el-button>',
      '      <span class="ws-state" :class="wsStateClass" v-if="selectedId"><span class="dot"></span>{{ wsStateText }}</span>',
      '    </div>',
      '    <div class="right">',
      '      <span class="clock-toggle"><span class="clock-toggle-label">音效</span><el-switch v-model="soundEnabled"></el-switch></span>',
      '      <span class="clock-toggle"><span class="clock-toggle-label">语音</span><el-switch v-model="voiceEnabled"></el-switch></span>',
      '      <el-button size="small" icon="el-icon-full-screen" @click="enterCinema">影院模式</el-button>',
      '      <el-button v-if="selectedId" size="small" icon="el-icon-monitor" @click="openScreen">投屏页</el-button>',
      '      <el-button v-if="isAdmin && selectedId" size="small" type="primary" icon="el-icon-trophy" @click="goManage">管理赛事</el-button>',
      '      <el-button v-else-if="!isAdmin" size="small" icon="el-icon-lock" @click="openLogin">管理员登录</el-button>',
      '    </div>',
      '  </div>',
      '',
      '  <el-alert v-if="error" :title="error" type="warning" show-icon :closable="false"></el-alert>',
      '',
      '  <div class="clock-stage" v-if="snapshot">',
      '    <div class="clock-stage-head">',
      '      <div>',
      '        <div class="clock-name">{{ snapshot.tournamentName }}</div>',
      '        <div class="clock-sub">',
      '          <span>{{ tournamentStatusText }}</span>',
      '          <span v-if="snapshot.buyInCents">买入 {{ fmtMoney(snapshot.buyInCents, currency) }}</span>',
      '          <span v-if="snapshot.bountyCents">赏金 {{ fmtMoney(snapshot.bountyCents, currency) }}</span>',
      '          <span>本地时间 {{ currentTimeText }}</span>',
      '        </div>',
      '      </div>',
      '      <div class="clock-state-tags">',
      '        <el-tag :type="timerTagType" effect="dark">{{ timerStatusText }}</el-tag>',
      '        <el-tag v-if="snapshot.registrationClosed" type="info" effect="plain" size="small">报名已截止</el-tag>',
      '        <el-tag v-if="snapshot.autoAdvance" type="success" effect="plain" size="small">自动换级</el-tag>',
      '        <el-tag v-else type="warning" effect="plain" size="small">手动换级</el-tag>',
      '      </div>',
      '    </div>',
      '',
      '    <div class="clock-main">',
      '      <div class="clock-side">',
      '        <div class="blind-block">',
      '          <div class="blind-caption">当前盲注</div>',
      '          <div class="blind-values" v-if="!snapshot.isBreak">',
      '            <span class="blind-value">{{ fmtNumber(snapshot.smallBlind) }}</span>',
      '            <span class="blind-slash">/</span>',
      '            <span class="blind-value">{{ fmtNumber(snapshot.bigBlind) }}</span>',
      '          </div>',
      '          <div class="blind-values" v-else>',
      '            <span class="blind-value" style="color: var(--gold)">休息</span>',
      '          </div>',
      '          <div class="blind-ante">{{ anteText }}</div>',
      '        </div>',
      '        <div class="clock-stats">',
      '          <div class="clock-stat"><span class="label">在场选手</span><span class="value">{{ activePlayers }} <small class="muted">人</small></span></div>',
      '          <div class="clock-stat"><span class="label">总筹码</span><span class="value">{{ fmtNumber(snapshot.totalChips) }}</span></div>',
      '          <div class="clock-stat"><span class="label">平均筹码</span><span class="value">{{ fmtNumber(snapshot.avgStack) }}</span></div>',
      '        </div>',
      '      </div>',
      '',
      '      <div class="clock-center">',
      '        <div class="clock-timer" :class="timerClass">{{ timerText }}</div>',
      '        <div class="clock-level-label">',
      '          <span :class="{ \'break-label\': snapshot.isBreak }">{{ levelCaption }}</span>',
      '        </div>',
      '        <div class="clock-progress">',
      '          <div class="clock-progress-inner" :class="{ danger: progressDanger }" :style="{ width: progressPct + \'%\' }"></div>',
      '        </div>',
      '        <div class="clock-status-line">',
      '          <span v-if="timerStatus === \'RUNNING\'">剩余 {{ fmtDuration(displayRemaining) }}</span>',
      '          <span v-else-if="timerStatus === \'OVERTIME\'">已进入加时 {{ fmtDuration(displayOvertime) }}</span>',
      '          <span v-else-if="timerStatus === \'PAUSED\'">计时暂停中</span>',
      '          <span v-else-if="timerStatus === \'IDLE\'">等待开始 · 本关 {{ secondsToLabel(snapshot.durationSeconds) }}</span>',
      '          <span v-else>比赛已结束</span>',
      '          <span v-if="snapshot.levelEndsAt && timerStatus === \'RUNNING\'">{{ fmtTime(snapshot.levelEndsAt) }} 换级</span>',
      '        </div>',
      '      </div>',
      '',
      '      <div class="clock-side right">',
      '        <div class="next-blinds">',
      '          <div class="caption">下一级别</div>',
      '          <div class="values">{{ nextBlindText }}</div>',
      '        </div>',
      '        <div class="clock-stats">',
      '          <div class="clock-stat"><span class="label">奖池</span><span class="value gold">{{ fmtMoney(snapshot.prizePoolCents, currency) }}</span></div>',
      '          <div class="clock-stat"><span class="label">赏金池</span><span class="value">{{ fmtMoney(snapshot.bountyPoolCents, currency) }}</span></div>',
      '          <div class="clock-stat"><span class="label">报名 / 进钱圈</span><span class="value">{{ snapshot.entriesTotal }} <small class="muted">/ {{ snapshot.paidPlaces || 0 }} 人</small></span></div>',
      '        </div>',
      '      </div>',
      '    </div>',
      '',
      '    <div class="clock-bottom">',
      '      <div class="clock-bottom-card">',
      '        <div class="card-head"><span>奖励分配</span><span v-if="snapshot.paidPlaces">奖励前 {{ snapshot.paidPlaces }} 名</span></div>',
      '        <div class="payout-mini" v-if="payoutRows.length">',
      '          <div class="payout-mini-row" v-for="row in payoutRows.slice(0, 5)" :key="row.rank">',
      '            <span class="rank">{{ row.rankLabel }}</span>',
      '            <span class="pct">{{ Number(row.percentage) }}%</span>',
      '            <span class="amount">{{ fmtMoney(row.amountCents, currency) }}</span>',
      '          </div>',
      '        </div>',
      '        <div class="muted small" v-else>暂无奖励配置</div>',
      '      </div>',
      '      <div class="clock-bottom-card">',
      '        <div class="card-head"><span>现场动态</span><span>最新 {{ clockEvents.length }} 条</span></div>',
      '        <div class="event-list" v-if="clockEvents.length">',
      '          <div class="event-row" v-for="(event, index) in clockEvents" :key="index">',
      '            <span class="time">{{ fmtTime(event.createdAt) }}</span>',
      '            <span class="type">{{ eventType(event.type) }}</span>',
      '            <span class="msg">{{ event.message }}</span>',
      '          </div>',
      '        </div>',
      '        <div class="muted small" v-else>暂无动态</div>',
      '      </div>',
      '    </div>',
      '  </div>',
      '',
      '  <div class="clock-stage clock-empty" v-else>',
      '    <div class="icon">♠</div>',
      '    <div>暂无进行中的赛事</div>',
      '    <el-button v-if="!screenMode && isAdmin" type="primary" icon="el-icon-plus" @click="$router.push(\'/tournaments\')">创建赛事</el-button>',
      '    <el-button v-else-if="!screenMode" icon="el-icon-lock" @click="openLogin">管理员登录</el-button>',
      '  </div>',
      '',
      '  <div class="clock-admin-bar" v-if="!screenMode && snapshot && isAdmin">',
      '    <template v-if="!finished">',
      '      <el-button v-if="timerStatus === \'IDLE\'" type="success" size="small" icon="el-icon-video-play" :loading="actionBusy === \'start\'" @click="startOrResume">开始比赛</el-button>',
      '      <el-button v-else-if="timerStatus === \'PAUSED\'" type="success" size="small" icon="el-icon-video-play" :loading="actionBusy === \'resume\'" @click="startOrResume">继续</el-button>',
      '      <el-button v-else type="warning" size="small" icon="el-icon-video-pause" :loading="actionBusy === \'pause\'" @click="pause">暂停</el-button>',
      '      <el-button size="small" icon="el-icon-d-arrow-left" :disabled="actionBusy !== \'\'" @click="previousLevel">上一关</el-button>',
      '      <el-button size="small" icon="el-icon-d-arrow-right" :disabled="actionBusy !== \'\' || !snapshot.nextLevel" @click="nextLevel">下一关</el-button>',
      '      <el-button size="small" icon="el-icon-plus" :disabled="actionBusy !== \'\'" @click="addTime(60)">+1 分钟</el-button>',
      '      <el-button size="small" icon="el-icon-minus" :disabled="actionBusy !== \'\'" @click="addTime(-60)">-1 分钟</el-button>',
      '      <el-button size="small" type="danger" plain icon="el-icon-refresh-left" :disabled="actionBusy !== \'\'" @click="resetTimer">重置</el-button>',
      '      <span class="spacer"></span>',
      '      <span class="muted small">自动换级</span>',
      '      <el-switch :value="snapshot.autoAdvance" @change="autoAdvanceChanged"></el-switch>',
      '      <el-button v-if="!snapshot.registrationClosed" size="small" :loading="actionBusy === \'close\'" @click="closeRegistration">关闭报名</el-button>',
      '    </template>',
      '    <template v-else>',
      '      <span class="text-gold">比赛已结束</span>',
      '      <span class="spacer"></span>',
      '    </template>',
      '    <el-button size="small" icon="el-icon-trophy" @click="goManage">赛事管理</el-button>',
      '  </div>',
      '  <div class="clock-admin-bar" v-else-if="!screenMode && snapshot && !isAdmin">',
      '    <span class="muted small">当前为只读展示模式，管理操作需要管理员口令。</span>',
      '    <span class="spacer"></span>',
      '    <el-button size="small" type="primary" icon="el-icon-lock" @click="openLogin">管理员登录</el-button>',
      '  </div>',
      '</div>'
    ].join('')
  };

  window.PokerPages.Clock = ClockPage;
})();
