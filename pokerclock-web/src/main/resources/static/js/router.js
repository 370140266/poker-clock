/* Hash 路由 */
(function () {
  var routes = [
    { path: '/', redirect: '/clock' },
    {
      path: '/clock/:id?',
      component: window.PokerPages.Clock,
      meta: { title: '大屏计时', public: true }
    },
    {
      path: '/screen/:id?',
      component: window.PokerPages.Clock,
      meta: { title: '投屏展示', public: true, bare: true, screen: true }
    },
    {
      path: '/join/:id',
      component: window.PokerPages.PublicRegister,
      meta: { title: '自助报名', public: true, bare: true }
    },
    {
      path: '/points/:token',
      component: window.PokerPages.PublicPoints,
      meta: { title: '我的积分', public: true, bare: true }
    },
    {
      path: '/tournaments',
      component: window.PokerPages.Tournaments,
      meta: { title: '赛事管理', admin: true }
    },
    {
      path: '/tournaments/:id',
      component: window.PokerPages.TournamentDetail,
      meta: { title: '赛事详情', admin: true }
    },
    {
      path: '/players',
      component: window.PokerPages.Players,
      meta: { title: '玩家管理', admin: true }
    },
    {
      path: '/points',
      component: window.PokerPages.Points,
      meta: { title: '积分管理', admin: true }
    },
    {
      path: '/history',
      component: window.PokerPages.Stats,
      meta: { title: '历史与统计', admin: true }
    },
    {
      path: '/tools',
      component: window.PokerPages.Tools,
      meta: { title: '扑克工具箱', admin: true }
    },
    {
      path: '/templates',
      component: window.PokerPages.Templates,
      meta: { title: '模板管理', admin: true }
    },
    {
      path: '/settings',
      component: window.PokerPages.Settings,
      meta: { title: '系统设置', admin: true }
    },
    { path: '*', redirect: '/clock' }
  ];

  var router = new VueRouter({
    mode: 'hash',
    routes: routes
  });

  router.beforeEach(function (to, from, next) {
    document.title = (to.meta && to.meta.title ? to.meta.title + ' · ' : '') + 'PokerClock';
    if (to.meta && to.meta.admin && !PokerAuth.isLoggedIn()) {
      next({ path: '/clock', query: { login: '1', redirect: to.fullPath } });
      return;
    }
    next();
  });

  window.PokerRouter = router;
})();
