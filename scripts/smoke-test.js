#!/usr/bin/env node
/*
 * PokerClock API 冒烟测试。需要服务已在 http://localhost:8080 启动。
 * 用法: node scripts/smoke-test.js
 * 注意: 会在数据库中创建一场名为「冒烟测试赛」的赛事。
 */
const http = require('http');

const HOST = process.env.POKERCLOCK_HOST || 'localhost';
const PORT = Number(process.env.POKERCLOCK_PORT || 8080);
let token = null;

function request(method, path, body) {
  return new Promise((resolve, reject) => {
    const payload = body === undefined ? null : JSON.stringify(body);
    const headers = { 'Content-Type': 'application/json' };
    if (token) headers['X-Admin-Token'] = token;
    if (payload) headers['Content-Length'] = Buffer.byteLength(payload);
    const req = http.request({ host: HOST, port: PORT, method, path, headers }, (res) => {
      let text = '';
      res.on('data', (chunk) => (text += chunk));
      res.on('end', () => {
        let json = null;
        try { json = JSON.parse(text); } catch (e) { /* plain text */ }
        resolve({ status: res.statusCode, body: json, text });
      });
    });
    req.on('error', reject);
    if (payload) req.write(payload);
    req.end();
  });
}

function ok(res, label) {
  if (res.status !== 200 || !res.body || res.body.code !== 0) {
    throw new Error(label + ' 失败: HTTP ' + res.status + ' ' + (res.body ? res.body.message : res.text));
  }
  return res.body.data;
}

function check(condition, message) {
  if (!condition) throw new Error('断言失败: ' + message);
}

(async () => {
  console.log('1. 登录');
  const auth = ok(await request('POST', '/api/auth/login', { password: process.env.POKERCLOCK_ADMIN_PASSWORD || 'poker123' }), '登录');
  token = auth.token;
  check(auth.expiresAt > Date.now(), 'token 应有有效期');

  console.log('2. 读取模板');
  const structures = ok(await request('GET', '/api/structures'), '盲注模板');
  const templates = ok(await request('GET', '/api/payout-templates'), '奖励模板');
  check(structures.length >= 3, '内置盲注模板至少 3 套');
  check(templates.length >= 3, '内置奖励模板至少 3 套');

  console.log('3. 创建赛事');
  const created = ok(await request('POST', '/api/tournaments', {
    name: '冒烟测试赛 ' + new Date().toISOString(),
    structureId: structures[0].structure.id,
    payoutTemplateId: templates[0].template.id,
    buyInCents: 10000,
    feeCents: 1000,
    bountyCents: 2000,
    addOnCents: 5000,
    addOnChips: 10000,
    startingStack: 10000,
    tableCount: 2,
    seatsPerTable: 9,
    lateEntryUntilLevel: 6,
    maxReentries: 2,
    rebuyUntilLevel: 8,
    addonUntilLevel: 6,
    currencySymbol: '¥',
    note: '自动冒烟测试'
  }), '创建赛事');
  const id = created.tournament.id;
  check(created.levels.length > 0, '赛事应克隆盲注级别');
  console.log('   赛事 id =', id, '级别数 =', created.levels.length);

  console.log('4. 报名 4 人');
  const names = ['张三', '李四', '王五', '赵六'];
  const entries = [];
  for (const name of names) {
    entries.push(ok(await request('POST', '/api/tournaments/' + id + '/entries', { name, paid: true }), '报名 ' + name));
  }
  check(entries.length === 4, '应有 4 条报名');
  check(entries[0].totalChargeCents === 13000, '单条报名应收取 100+20+10=130 元');
  check(entries[0].outstandingChargeCents === 0, '已付款应无欠款');

  console.log('5. 开始计时');
  const started = ok(await request('POST', '/api/tournaments/' + id + '/timer/start', {}), '开始计时');
  check(started.timerStatus === 'RUNNING', '计时状态应为 RUNNING');

  console.log('6. Rebuy / Add-on');
  const rebuy = ok(await request('POST', '/api/tournaments/' + id + '/entries/' + entries[0].id + '/rebuy', { paid: true }), 'rebuy');
  check(rebuy.chips === 20000, 'rebuy 后筹码应增加 10000');
  const addon = ok(await request('POST', '/api/tournaments/' + id + '/entries/' + entries[1].id + '/addon', { paid: true }), 'addon');
  check(addon.chips === 20000, 'add-on 后筹码应增加 10000');

  console.log('7. 暂停 / 继续 / 下一关 / 加时');
  const paused = ok(await request('POST', '/api/tournaments/' + id + '/timer/pause', { expectedVersion: started.version }), '暂停');
  check(paused.timerStatus === 'PAUSED', '暂停后状态应为 PAUSED');
  const resumed = ok(await request('POST', '/api/tournaments/' + id + '/timer/resume', { expectedVersion: paused.version }), '继续');
  check(resumed.timerStatus === 'RUNNING', '继续后状态应为 RUNNING');
  const next = ok(await request('POST', '/api/tournaments/' + id + '/timer/next', { expectedVersion: resumed.version }), '下一关');
  check(next.levelOrder === 2 || next.levelOrder === 3, '应进入下一级别');
  const added = ok(await request('POST', '/api/tournaments/' + id + '/timer/add-time', { expectedVersion: next.version, seconds: 30 }), '加时');
  check(added.remainingMs > next.remainingMs, '加时后剩余时间应增加');
  const conflict = await request('POST', '/api/tournaments/' + id + '/timer/pause', { expectedVersion: 1 });
  check(conflict.status === 409, '过期 version 应返回 409');

  console.log('8. 座位抽签');
  const seating = ok(await request('POST', '/api/tournaments/' + id + '/seating/draw', { tableCount: 1, seatsPerTable: 9 }), '座位抽签');
  check(seating.tables.length === 1, '应只有 1 桌');
  const assigned = seating.tables[0].seats.filter((seat) => seat.entryId != null).length;
  check(assigned === 4, '4 名在场选手都应被分配座位');

  console.log('9. 淘汰与赏金');
  ok(await request('POST', '/api/tournaments/' + id + '/entries/' + entries[3].id + '/eliminate',
    { eliminatorEntryId: entries[0].id, bountyType: 'PROGRESSIVE' }), '淘汰赵六');
  ok(await request('POST', '/api/tournaments/' + id + '/entries/' + entries[2].id + '/eliminate',
    { eliminatorEntryId: entries[1].id, bountyType: 'STANDARD' }), '淘汰王五');
  ok(await request('POST', '/api/tournaments/' + id + '/entries/' + entries[1].id + '/eliminate',
    { eliminatorEntryId: entries[0].id, bountyType: 'STANDARD' }), '淘汰李四');
  const lastEliminate = await request('POST', '/api/tournaments/' + id + '/entries/' + entries[0].id + '/eliminate', {});
  check(lastEliminate.status === 400, '最后一名在场选手不能被淘汰');
  const knockouts = ok(await request('GET', '/api/tournaments/' + id + '/knockouts'), '淘汰记录');
  check(knockouts.length === 3, '应有 3 条淘汰记录');

  console.log('10. 结算');
  const detail = ok(await request('GET', '/api/tournaments/' + id), '赛事详情');
  check(detail.clock.playersActive === 1, '应剩 1 名在场选手');
  const finalized = ok(await request('POST', '/api/tournaments/' + id + '/finalize', {}), '结算赛事');
  check(finalized.tournament.status === 'FINISHED', '赛事状态应为 FINISHED');
  const ledger = ok(await request('GET', '/api/tournaments/' + id + '/settlement'), '结算明细');
  check(ledger.balanced === true, '账目应平衡');
  const netSum = ledger.players.reduce((sum, row) => sum + row.netCents, 0);
  check(netSum === 0, '玩家净额合计应为 0，实际 ' + netSum);
  check(ledger.totalChargesCents - ledger.feeTotalCents - ledger.foodTotalCents === ledger.totalAwardsCents,
    '游戏支出（不含服务费/餐费）应等于奖励合计');
  console.log('   奖池 =', ledger.prizePoolCents / 100, '元，赏金池 =', ledger.bountyPoolCents / 100,
    '元，转账建议 =', ledger.transfers.length);

  console.log('11. 座位与公开接口');
  const seatingAfter = ok(await request('GET', '/api/tournaments/' + id + '/seating'), '座位视图');
  check(seatingAfter.tables.length === 1, '应只有 1 桌');
  const publicList = ok(await request('GET', '/api/public/tournaments'), '公开赛事列表');
  check(publicList.some((item) => item.id === id), '公开列表应包含已结束赛事');
  const publicClock = ok(await request('GET', '/api/public/clock/' + id), '公开计时快照');
  check(publicClock.tournamentId === id, '公开快照赛事 id 应匹配');
  check(!('feeTotalCents' in publicClock) && !('foodTotalCents' in publicClock),
    '公开快照不应暴露主办方服务费/餐费收入');
  check(JSON.stringify(publicClock).indexOf('phone') < 0, '公开快照不应包含玩家电话');

  console.log('11.5 未登录写入应被拒绝');
  const savedToken = token;
  token = null;
  const unauthorized = await request('POST', '/api/tournaments', { name: 'x', structureId: 1 });
  token = savedToken;
  check(unauthorized.status === 401, '未登录写接口应返回 401，实际 ' + unauthorized.status);

  console.log('12. 统计');
  const overview = ok(await request('GET', '/api/stats/overview'), '统计总览');
  check(overview.tournamentsFinished >= 1, '完赛数应至少为 1');
  const leaderboard = ok(await request('GET', '/api/stats/leaderboard'), '排行榜');
  check(leaderboard.length >= 4, '排行榜应至少包含 4 名玩家');
  console.log('   冠军 =', leaderboard[0].playerName, '积分 =', leaderboard[0].points);

  console.log('13. 工具计算（赔率 / ICM / 边池）');
  const odds = ok(await request('POST', '/api/tools/odds', {
    names: ['Hero', 'Villain'],
    hero: ['As', 'Ah'],
    villains: [['Ks', 'Kh']],
    iterations: 2000
  }), '赔率计算');
  check(odds.players.length === 2, '赔率应返回 2 名玩家');
  check(odds.players[0].equityPct > 60, 'AA 对抗 KK 应有明显优势');
  check(Math.abs(odds.players.reduce((s, p) => s + p.equityPct, 0) - 100) < 0.5, '权益合计应为 100%');

  const icm = ok(await request('POST', '/api/tools/icm', {
    names: ['Big', 'Small'],
    stacks: [3000, 1000],
    payouts: [10000, 4000]
  }), 'ICM 计算');
  const big = icm.rows.filter((row) => row.name === 'Big')[0];
  const small = icm.rows.filter((row) => row.name === 'Small')[0];
  check(big.icmCents === 8500 && small.icmCents === 5500,
    'ICM 应按筹码优势分配（期望 8500/5500，实际 ' + big.icmCents + '/' + small.icmCents + '）');
  check(big.icmCents + small.icmCents === icm.totalPrizeCents, 'ICM 权益合计应等于奖金总额');

  const side = ok(await request('POST', '/api/tools/side-pots', {
    players: [
      { name: 'A', contribution: 100, folded: false },
      { name: 'B', contribution: 200, folded: false },
      { name: 'C', contribution: 300, folded: false }
    ]
  }), '边池计算');
  check(side.pots.length === 2 && side.pots[0].amount === 300 && side.pots[1].amount === 200,
    '边池分层应为 300/200');
  check(side.returned.length === 1 && side.returned[0].amount === 100, 'C 的 100 未被跟注应退回');

  console.log('14. 扫码自助报名与积分');
  const stamp = Date.now();
  const joinTournament = ok(await request('POST', '/api/tournaments', {
    name: '扫码报名测试 ' + stamp,
    structureId: structures[0].structure.id,
    payoutTemplateId: templates[0].template.id,
    buyInCents: 10000,
    feeCents: 1000,
    bountyCents: 0,
    startingStack: 10000,
    tableCount: 1,
    seatsPerTable: 9,
    currencySymbol: '¥'
  }), '创建报名测试赛事');
  const joinId = joinTournament.tournament.id;
  const publicInfo = ok(await request('GET', '/api/public/tournaments/' + joinId + '/registration-info'), '公开报名信息');
  check(publicInfo.registrationOpen === true, '草稿赛事应允许扫码报名');
  check(JSON.stringify(publicInfo).indexOf('phone') < 0, '公开报名信息不应包含电话');

  const applicantName = '扫码玩家' + stamp;
  const applicantPhone = '139' + String(stamp).slice(-8);
  const application = ok(await request('POST', '/api/public/tournaments/' + joinId + '/registrations', {
    name: applicantName,
    phone: applicantPhone,
    note: '自助扫码'
  }), '提交自助报名');
  check(application.status === 'PENDING', '自助报名应进入待审核');
  const duplicate = await request('POST', '/api/public/tournaments/' + joinId + '/registrations', {
    name: applicantName + '重复', phone: applicantPhone
  });
  check(duplicate.status === 409, '同一电话重复申请应返回 409');

  const pending = ok(await request('GET', '/api/tournaments/' + joinId + '/registrations?status=PENDING'), '待审报名列表');
  check(pending.some((row) => row.id === application.id), '管理员应能看到待审申请');
  const approved = ok(await request('POST', '/api/tournaments/' + joinId + '/registrations/' + application.id + '/approve',
    { paid: false, note: '冒烟审核' }), '审核通过自助报名');
  check(approved.status === 'APPROVED' && approved.entryId, '审核通过后应生成报名记录');
  const joinEntries = ok(await request('GET', '/api/tournaments/' + joinId + '/entries'), '报名测试赛事名单');
  check(joinEntries.some((entry) => entry.id === approved.entryId && entry.playerName === applicantName),
    '审核通过后名单应包含该玩家');
  check(joinEntries.filter((entry) => entry.id === approved.entryId)[0].outstandingChargeCents > 0,
    '挂账审核应保留待收报名费');

  const pointName = '积分玩家' + stamp;
  const pointUser = ok(await request('POST', '/api/points/users', {
    name: pointName, phone: applicantPhone, note: '冒烟积分', active: true
  }), '创建积分用户');
  check(pointUser.publicToken && pointUser.publicToken.length >= 16, '积分用户应生成查询令牌');
  const plus = ok(await request('POST', '/api/points/users/' + pointUser.id + '/adjust',
    { delta: 100, reason: '冒烟充值' }), '增加积分');
  check(plus.balance === 100, '增加后余额应为 100');
  const minus = ok(await request('POST', '/api/points/users/' + pointUser.id + '/adjust',
    { delta: -30, reason: '冒烟消费' }), '扣减积分');
  check(minus.balance === 70, '扣减后余额应为 70');
  const overdraw = await request('POST', '/api/points/users/' + pointUser.id + '/adjust',
    { delta: -1000, reason: '超额扣减' });
  check(overdraw.status === 400, '余额不足时应拒绝扣减');
  const publicPoints = ok(await request('GET', '/api/public/points/' + pointUser.publicToken), '公开积分查询');
  check(publicPoints.balance === 70 && publicPoints.transactions.length === 2, '公开积分应显示余额与流水');
  check(JSON.stringify(publicPoints).indexOf(applicantPhone) < 0, '公开积分页不应暴露电话');
  const badToken = await request('GET', '/api/public/points/not-a-real-token');
  check(badToken.status === 404, '无效积分令牌应返回 404');
  console.log('   报名赛事 id =', joinId, '积分用户 id =', pointUser.id);

  console.log('\n全部冒烟测试通过 ✓  赛事 id =', id);
})().catch((e) => {
  console.error('\n冒烟测试失败:', e.message);
  process.exit(1);
});
