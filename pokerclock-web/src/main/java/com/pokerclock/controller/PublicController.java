package com.pokerclock.controller;

import com.pokerclock.common.api.R;
import com.pokerclock.common.exception.BizException;
import com.pokerclock.model.vo.ClockSnapshot;
import com.pokerclock.model.vo.TournamentDetailVO;
import com.pokerclock.model.vo.TournamentSummaryVO;
import com.pokerclock.service.SettingsService;
import com.pokerclock.service.TimerService;
import com.pokerclock.service.TournamentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.servlet.http.HttpServletRequest;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.NetworkInterface;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/public")
public class PublicController {

    private final TournamentService tournamentService;
    private final TimerService timerService;
    private final SettingsService settingsService;

    public PublicController(TournamentService tournamentService, TimerService timerService,
                            SettingsService settingsService) {
        this.tournamentService = tournamentService;
        this.timerService = timerService;
        this.settingsService = settingsService;
    }

    @GetMapping("/health")
    public R<Map<String, Object>> health() {
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("status", "UP");
        data.put("serverNow", System.currentTimeMillis());
        data.put("app", "PokerClock");
        return R.ok(data);
    }

    @GetMapping("/settings")
    public R<Map<String, String>> settings() {
        return R.ok(settingsService.getPublic());
    }

    /**
     * 返回当前服务可被局域网手机访问的地址，供管理端生成报名/积分二维码。
     * 如果管理员在系统设置中填写了“对外访问地址”，前端会优先使用该配置。
     */
    @GetMapping("/network")
    public R<Map<String, Object>> network(HttpServletRequest request) {
        List<String> addresses = new ArrayList<String>();
        String preferred = null;
        try {
            Enumeration<NetworkInterface> interfaces = NetworkInterface.getNetworkInterfaces();
            while (interfaces != null && interfaces.hasMoreElements()) {
                NetworkInterface networkInterface = interfaces.nextElement();
                if (!networkInterface.isUp() || networkInterface.isLoopback()) {
                    continue;
                }
                try {
                    if (networkInterface.isVirtual()) {
                        continue;
                    }
                } catch (Exception ignored) {
                }
                Enumeration<InetAddress> inetAddresses = networkInterface.getInetAddresses();
                while (inetAddresses.hasMoreElements()) {
                    InetAddress address = inetAddresses.nextElement();
                    if (!(address instanceof Inet4Address) || address.isLoopbackAddress()) {
                        continue;
                    }
                    String host = address.getHostAddress();
                    if (host == null || host.startsWith("169.254.")) {
                        continue;
                    }
                    if (!addresses.contains(host)) {
                        addresses.add(host);
                    }
                    if (preferred == null && address.isSiteLocalAddress()) {
                        preferred = host;
                    }
                }
            }
        } catch (Exception ignored) {
        }
        if (preferred == null && !addresses.isEmpty()) {
            preferred = addresses.get(0);
        }
        if (preferred == null) {
            preferred = request.getServerName();
        }
        String scheme = request.getHeader("X-Forwarded-Proto");
        if (scheme == null || scheme.trim().isEmpty()) {
            scheme = request.getScheme();
        }
        scheme = scheme.split(",")[0].trim();
        int port = request.getServerPort();
        String hostPort = preferred;
        boolean defaultPort = ("http".equalsIgnoreCase(scheme) && port == 80)
                || ("https".equalsIgnoreCase(scheme) && port == 443);
        if (!defaultPort) {
            hostPort = preferred + ":" + port;
        }
        Map<String, Object> data = new LinkedHashMap<String, Object>();
        data.put("lanBaseUrl", scheme + "://" + hostPort);
        data.put("lanAddresses", addresses);
        data.put("port", port);
        return R.ok(data);
    }

    @GetMapping("/tournaments")
    public R<List<TournamentSummaryVO>> tournaments() {
        List<TournamentSummaryVO> all = tournamentService.list(null, null);
        List<TournamentSummaryVO> visible = new ArrayList<TournamentSummaryVO>();
        for (TournamentSummaryVO item : all) {
            if (!"DRAFT".equals(item.getStatus()) && !"CANCELLED".equals(item.getStatus())) {
                visible.add(item);
            }
        }
        return R.ok(visible);
    }

    @GetMapping("/tournaments/{id}")
    public R<TournamentDetailVO> tournament(@PathVariable Long id) {
        TournamentDetailVO detail = tournamentService.detail(id);
        if ("DRAFT".equals(detail.getTournament().getStatus())) {
            throw BizException.notFound("赛事不存在");
        }
        return R.ok(detail);
    }

    @GetMapping("/clock/{id}")
    public R<ClockSnapshot> clock(@PathVariable Long id) {
        return R.ok(timerService.snapshot(id));
    }
}
