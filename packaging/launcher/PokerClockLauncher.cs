using System;
using System.Collections.Generic;
using System.Diagnostics;
using System.Drawing;
using System.IO;
using System.Net;
using System.Text;
using System.Threading;
using System.Windows.Forms;
using Microsoft.Win32;
using System.Reflection;

[assembly: AssemblyTitle("PokerClock 扑克赛事管理系统")]
[assembly: AssemblyDescription("PokerClock 扑克赛事管理系统启动器")]
[assembly: AssemblyProduct("PokerClock")]
[assembly: AssemblyCompany("PokerClock")]
[assembly: AssemblyCopyright("Copyright © 2026 PokerClock")]
[assembly: AssemblyVersion("1.0.0.0")]
[assembly: AssemblyFileVersion("1.0.0.0")]

namespace PokerClock
{
    internal static class Program
    {
        [STAThread]
        private static void Main(string[] args)
        {
            bool silent = HasArgument(args, "--silent") || HasArgument(args, "--no-browser");
            Application.EnableVisualStyles();
            Application.SetCompatibleTextRenderingDefault(false);

            AppEnvironment env;
            try
            {
                env = new AppEnvironment();
            }
            catch (Exception ex)
            {
                MessageBox.Show("PokerClock 初始化失败：\r\n" + ex.Message, "PokerClock",
                    MessageBoxButtons.OK, MessageBoxIcon.Error);
                return;
            }

            // 服务已经在运行（例如从命令行启动过），直接打开浏览器。
            if (env.IsHealthy())
            {
                if (!silent)
                {
                    env.OpenBrowser("/");
                }
                return;
            }

            bool createdNew;
            using (Mutex mutex = new Mutex(true, "Local\\PokerClock.Launcher", out createdNew))
            {
                if (!createdNew)
                {
                    // 另一个启动器正在拉起服务，稍等后打开浏览器。
                    env.WaitHealthy(15000);
                    if (!silent)
                    {
                        env.OpenBrowser("/");
                    }
                    return;
                }

                try
                {
                    Application.Run(new TrayContext(env, silent));
                }
                catch (Exception ex)
                {
                    MessageBox.Show("PokerClock 启动失败：\r\n" + ex.Message + "\r\n\r\n日志目录：" + env.LogDirectory,
                        "PokerClock", MessageBoxButtons.OK, MessageBoxIcon.Error);
                }
                finally
                {
                    try
                    {
                        mutex.ReleaseMutex();
                    }
                    catch (Exception)
                    {
                    }
                }
            }
        }

        private static bool HasArgument(string[] args, string expected)
        {
            if (args == null)
            {
                return false;
            }
            for (int i = 0; i < args.Length; i++)
            {
                if (string.Equals(args[i], expected, StringComparison.OrdinalIgnoreCase))
                {
                    return true;
                }
            }
            return false;
        }
    }

    internal sealed class AppEnvironment
    {
        private readonly Dictionary<string, string> config;

        public AppEnvironment()
        {
            BaseDirectory = Path.GetDirectoryName(Application.ExecutablePath);
            if (string.IsNullOrEmpty(BaseDirectory))
            {
                BaseDirectory = AppDomain.CurrentDomain.BaseDirectory;
            }

            JavaExe = Path.Combine(BaseDirectory, Path.Combine("runtime", Path.Combine("bin", "javaw.exe")));
            JarPath = Path.Combine(BaseDirectory, Path.Combine("app", "pokerclock.jar"));
            config = ReadConfig(Path.Combine(BaseDirectory, Path.Combine("config", "pokerclock.env")));

            string home = Environment.GetEnvironmentVariable("POKERCLOCK_HOME");
            if (!string.IsNullOrEmpty(home))
            {
                DataRoot = Path.GetFullPath(Environment.ExpandEnvironmentVariables(home));
            }
            else if (File.Exists(Path.Combine(BaseDirectory, "portable.flag")))
            {
                DataRoot = BaseDirectory;
            }
            else
            {
                DataRoot = Path.Combine(Environment.GetFolderPath(Environment.SpecialFolder.LocalApplicationData), "PokerClock");
            }
            DataRoot = Path.GetFullPath(DataRoot);
            LogDirectory = Path.Combine(DataRoot, "logs");
            LogPath = Path.Combine(LogDirectory, "pokerclock.log");

            Port = GetInt("SERVER_PORT", 8080);
            if (Port < 1 || Port > 65535)
            {
                Port = 8080;
            }

            string dbPath = Get("POKERCLOCK_DB_PATH");
            if (string.IsNullOrEmpty(dbPath))
            {
                dbPath = Path.Combine(DataRoot, Path.Combine("data", "pokerclock.db"));
            }
            else if (!Path.IsPathRooted(dbPath))
            {
                dbPath = Path.Combine(DataRoot, dbPath);
            }
            DbPath = Path.GetFullPath(dbPath);
            AdminPassword = Get("POKERCLOCK_ADMIN_PASSWORD");

            JvmOptions = Get("JAVA_OPTS");
            if (string.IsNullOrEmpty(JvmOptions))
            {
                JvmOptions = "-Xms256m -Xmx1024m -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8";
            }

            OpenBrowserOnStart = GetBool("OPEN_BROWSER", true);
            HealthUrl = "http://127.0.0.1:" + Port + "/api/public/health";
        }

        public string BaseDirectory { get; private set; }
        public string JavaExe { get; private set; }
        public string JarPath { get; private set; }
        public string DataRoot { get; private set; }
        public string LogDirectory { get; private set; }
        public string LogPath { get; private set; }
        public string DbPath { get; private set; }
        public string AdminPassword { get; private set; }
        public string JvmOptions { get; private set; }
        public string HealthUrl { get; private set; }
        public int Port { get; private set; }
        public bool OpenBrowserOnStart { get; private set; }

        public bool IsHealthy()
        {
            try
            {
                HttpWebRequest request = (HttpWebRequest)WebRequest.Create(HealthUrl);
                request.Method = "GET";
                request.Timeout = 1500;
                request.ReadWriteTimeout = 1500;
                request.KeepAlive = false;
                request.Proxy = null;
                request.UserAgent = "PokerClockLauncher";
                using (HttpWebResponse response = (HttpWebResponse)request.GetResponse())
                using (Stream stream = response.GetResponseStream())
                using (StreamReader reader = new StreamReader(stream, Encoding.UTF8))
                {
                    string body = reader.ReadToEnd();
                    return response.StatusCode == HttpStatusCode.OK
                        && body.IndexOf("\"app\":\"PokerClock\"", StringComparison.Ordinal) >= 0;
                }
            }
            catch (Exception)
            {
                return false;
            }
        }

        public bool WaitHealthy(int milliseconds)
        {
            Stopwatch watch = Stopwatch.StartNew();
            while (watch.ElapsedMilliseconds < milliseconds)
            {
                if (IsHealthy())
                {
                    return true;
                }
                Thread.Sleep(300);
            }
            return false;
        }

        public void OpenBrowser(string path)
        {
            string suffix = string.IsNullOrEmpty(path) ? "/" : path;
            if (suffix[0] != '/')
            {
                suffix = "/" + suffix;
            }
            string url = "http://127.0.0.1:" + Port + suffix;
            try
            {
                Process.Start(new ProcessStartInfo(url) { UseShellExecute = true });
            }
            catch (Exception)
            {
            }
        }

        private string Get(string key)
        {
            string value;
            return config.TryGetValue(key, out value) ? value : null;
        }

        private int GetInt(string key, int fallback)
        {
            string value = Get(key);
            int parsed;
            if (!string.IsNullOrEmpty(value) && int.TryParse(value, out parsed))
            {
                return parsed;
            }
            return fallback;
        }

        private bool GetBool(string key, bool fallback)
        {
            string value = Get(key);
            if (string.IsNullOrEmpty(value))
            {
                return fallback;
            }
            value = value.Trim().ToLowerInvariant();
            if (value == "1" || value == "true" || value == "yes" || value == "on")
            {
                return true;
            }
            if (value == "0" || value == "false" || value == "no" || value == "off")
            {
                return false;
            }
            return fallback;
        }

        private static Dictionary<string, string> ReadConfig(string path)
        {
            Dictionary<string, string> result = new Dictionary<string, string>(StringComparer.OrdinalIgnoreCase);
            if (!File.Exists(path))
            {
                return result;
            }
            foreach (string rawLine in File.ReadAllLines(path, Encoding.UTF8))
            {
                string line = rawLine.Trim();
                if (line.Length == 0 || line.StartsWith("#"))
                {
                    continue;
                }
                int index = line.IndexOf('=');
                if (index <= 0)
                {
                    continue;
                }
                string key = line.Substring(0, index).Trim();
                string value = line.Substring(index + 1).Trim();
                if (value.Length >= 2
                    && ((value[0] == '"' && value[value.Length - 1] == '"')
                        || (value[0] == '\'' && value[value.Length - 1] == '\'')))
                {
                    value = value.Substring(1, value.Length - 2);
                }
                value = Environment.ExpandEnvironmentVariables(value);
                result[key] = value;
            }
            return result;
        }
    }

    internal sealed class TrayContext : ApplicationContext
    {
        private readonly AppEnvironment env;
        private readonly bool silent;
        private readonly SynchronizationContext uiContext;
        private readonly NotifyIcon tray;
        private readonly ToolStripMenuItem statusItem;
        private readonly ToolStripMenuItem startItem;
        private readonly ToolStripMenuItem stopItem;
        private readonly ToolStripMenuItem autoStartItem;
        private readonly System.Windows.Forms.Timer stateTimer;
        private readonly object logLock = new object();
        private Process server;
        private StreamWriter logWriter;
        private int startGeneration;
        private bool exitReported;

        public TrayContext(AppEnvironment env, bool silent)
        {
            this.env = env;
            this.silent = silent;
            SynchronizationContext.SetSynchronizationContext(new WindowsFormsSynchronizationContext());
            uiContext = SynchronizationContext.Current;

            Directory.CreateDirectory(env.DataRoot);
            Directory.CreateDirectory(env.LogDirectory);
            string dbDirectory = Path.GetDirectoryName(env.DbPath);
            if (!string.IsNullOrEmpty(dbDirectory))
            {
                Directory.CreateDirectory(dbDirectory);
            }
            OpenLog();

            statusItem = new ToolStripMenuItem("服务状态：正在启动...");
            statusItem.Enabled = false;

            ToolStripMenuItem openItem = new ToolStripMenuItem("打开管理界面");
            openItem.Click += delegate { env.OpenBrowser("/"); };

            ToolStripMenuItem displayItem = new ToolStripMenuItem("打开大屏计时");
            displayItem.Click += delegate { env.OpenBrowser("/#/clock"); };

            ToolStripMenuItem dataItem = new ToolStripMenuItem("打开数据目录");
            dataItem.Click += delegate { OpenDataDirectory(); };

            ToolStripMenuItem logItem = new ToolStripMenuItem("查看运行日志");
            logItem.Click += delegate { OpenLogFile(); };

            startItem = new ToolStripMenuItem("启动服务");
            startItem.Click += delegate { StartServer(); };

            stopItem = new ToolStripMenuItem("停止服务");
            stopItem.Click += delegate { StopServer(); };

            autoStartItem = new ToolStripMenuItem("开机自动启动");
            autoStartItem.Checked = IsAutoStartEnabled();
            autoStartItem.Click += delegate { ToggleAutoStart(); };

            ToolStripMenuItem exitItem = new ToolStripMenuItem("退出");
            exitItem.Click += delegate { ExitApplication(); };

            ContextMenuStrip menu = new ContextMenuStrip();
            menu.Items.Add(statusItem);
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(openItem);
            menu.Items.Add(displayItem);
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(dataItem);
            menu.Items.Add(logItem);
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(startItem);
            menu.Items.Add(stopItem);
            menu.Items.Add(autoStartItem);
            menu.Items.Add(new ToolStripSeparator());
            menu.Items.Add(exitItem);

            tray = new NotifyIcon();
            tray.Text = "PokerClock 扑克赛事管理系统";
            try
            {
                tray.Icon = Icon.ExtractAssociatedIcon(Application.ExecutablePath);
            }
            catch (Exception)
            {
                tray.Icon = SystemIcons.Application;
            }
            tray.ContextMenuStrip = menu;
            tray.DoubleClick += delegate { env.OpenBrowser("/"); };
            tray.Visible = true;

            stateTimer = new System.Windows.Forms.Timer();
            stateTimer.Interval = 1500;
            stateTimer.Tick += delegate { RefreshState(); };
            stateTimer.Start();

            UpdateMenuState(false);
            StartServer();
        }

        private void StartServer()
        {
            if (server != null && !server.HasExited)
            {
                return;
            }
            if (!File.Exists(env.JavaExe))
            {
                ShowError("找不到内置 Java 运行环境：\r\n" + env.JavaExe + "\r\n\r\n请重新安装 PokerClock。");
                return;
            }
            if (!File.Exists(env.JarPath))
            {
                ShowError("找不到程序文件：\r\n" + env.JarPath + "\r\n\r\n请重新安装 PokerClock。");
                return;
            }

            int generation = ++startGeneration;
            exitReported = false;
            UpdateMenuState(true);

            try
            {
                ProcessStartInfo info = new ProcessStartInfo();
                info.FileName = env.JavaExe;
                info.Arguments = env.JvmOptions + " -jar \"" + env.JarPath + "\"";
                info.WorkingDirectory = env.DataRoot;
                info.UseShellExecute = false;
                info.CreateNoWindow = true;
                info.WindowStyle = ProcessWindowStyle.Hidden;
                info.RedirectStandardOutput = true;
                info.RedirectStandardError = true;
                info.StandardOutputEncoding = Encoding.UTF8;
                info.StandardErrorEncoding = Encoding.UTF8;
                info.EnvironmentVariables["SERVER_PORT"] = env.Port.ToString();
                info.EnvironmentVariables["POKERCLOCK_DB_PATH"] = env.DbPath.Replace('\\', '/');
                if (!string.IsNullOrEmpty(env.AdminPassword))
                {
                    info.EnvironmentVariables["POKERCLOCK_ADMIN_PASSWORD"] = env.AdminPassword;
                }

                AppendSection("启动服务：端口 " + env.Port + "，数据目录 " + env.DataRoot);
                Process process = new Process();
                process.StartInfo = info;
                process.OutputDataReceived += delegate(object sender, DataReceivedEventArgs e)
                {
                    if (e.Data != null)
                    {
                        AppendLog(e.Data);
                    }
                };
                process.ErrorDataReceived += delegate(object sender, DataReceivedEventArgs e)
                {
                    if (e.Data != null)
                    {
                        AppendLog("[stderr] " + e.Data);
                    }
                };
                process.Start();
                process.BeginOutputReadLine();
                process.BeginErrorReadLine();
                server = process;

                ThreadPool.QueueUserWorkItem(delegate { MonitorStartup(generation, process); });
            }
            catch (Exception ex)
            {
                server = null;
                UpdateMenuState(false);
                ShowError("无法启动 Java 服务：\r\n" + ex.Message + "\r\n\r\n请查看日志：" + env.LogPath);
            }
        }

        private void MonitorStartup(int generation, Process process)
        {
            Stopwatch watch = Stopwatch.StartNew();
            bool ok = false;
            while (watch.ElapsedMilliseconds < 90000)
            {
                if (generation != startGeneration)
                {
                    return;
                }
                if (process.HasExited)
                {
                    break;
                }
                if (env.IsHealthy())
                {
                    ok = true;
                    break;
                }
                Thread.Sleep(400);
            }

            bool exited = process.HasExited;
            if (uiContext != null)
            {
                uiContext.Post(delegate { FinishStartup(generation, ok, exited); }, null);
            }
            else
            {
                FinishStartup(generation, ok, exited);
            }
        }

        private void FinishStartup(int generation, bool ok, bool exited)
        {
            if (generation != startGeneration)
            {
                return;
            }
            if (ok)
            {
                statusItem.Text = "服务状态：运行中（端口 " + env.Port + "）";
                UpdateMenuState(true);
                if (!silent && env.OpenBrowserOnStart)
                {
                    env.OpenBrowser("/");
                }
                tray.ShowBalloonTip(2500, "PokerClock", "服务已启动，浏览器将自动打开。", ToolTipIcon.Info);
                return;
            }

            exitReported = exited;
            statusItem.Text = exited ? "服务状态：已停止（启动失败）" : "服务状态：启动超时";
            UpdateMenuState(false);
            string hint = exited
                ? "Java 服务启动后立即退出，常见原因是端口 " + env.Port + " 被占用。"
                : "等待服务响应超过 90 秒。";
            ShowError(hint + "\r\n\r\n请查看日志：\r\n" + env.LogPath);
        }

        private void StopServer()
        {
            ++startGeneration;
            Process process = server;
            server = null;
            if (process != null && !process.HasExited)
            {
                AppendSection("停止服务");
                try
                {
                    ProcessStartInfo info = new ProcessStartInfo("taskkill", "/PID " + process.Id + " /T /F");
                    info.UseShellExecute = false;
                    info.CreateNoWindow = true;
                    info.WindowStyle = ProcessWindowStyle.Hidden;
                    using (Process killer = Process.Start(info))
                    {
                        if (killer != null)
                        {
                            killer.WaitForExit(5000);
                        }
                    }
                }
                catch (Exception)
                {
                    try
                    {
                        process.Kill();
                    }
                    catch (Exception)
                    {
                    }
                }
                try
                {
                    process.WaitForExit(5000);
                }
                catch (Exception)
                {
                }
            }
            statusItem.Text = "服务状态：已停止";
            UpdateMenuState(false);
        }

        private void RefreshState()
        {
            bool running = server != null && !server.HasExited;
            if (!running && server != null && !exitReported)
            {
                exitReported = true;
                statusItem.Text = "服务状态：已停止";
                UpdateMenuState(false);
                tray.ShowBalloonTip(4000, "PokerClock 服务已停止", "请查看日志，或从托盘菜单重新启动。", ToolTipIcon.Warning);
            }
        }

        private void UpdateMenuState(bool running)
        {
            startItem.Enabled = !running;
            stopItem.Enabled = running;
        }

        private void OpenDataDirectory()
        {
            try
            {
                Directory.CreateDirectory(env.DataRoot);
                Process.Start("explorer.exe", "\"" + env.DataRoot + "\"");
            }
            catch (Exception ex)
            {
                ShowError("无法打开数据目录：\r\n" + ex.Message);
            }
        }

        private void OpenLogFile()
        {
            try
            {
                Directory.CreateDirectory(env.LogDirectory);
                if (!File.Exists(env.LogPath))
                {
                    File.WriteAllText(env.LogPath, "PokerClock 尚无日志。" + Environment.NewLine, Encoding.UTF8);
                }
                Process.Start("notepad.exe", "\"" + env.LogPath + "\"");
            }
            catch (Exception ex)
            {
                ShowError("无法打开日志：\r\n" + ex.Message);
            }
        }

        private void ToggleAutoStart()
        {
            bool enable = !IsAutoStartEnabled();
            try
            {
                using (RegistryKey key = Registry.CurrentUser.CreateSubKey(@"Software\Microsoft\Windows\CurrentVersion\Run"))
                {
                    if (enable)
                    {
                        key.SetValue("PokerClock", "\"" + Application.ExecutablePath + "\" --silent");
                    }
                    else
                    {
                        key.DeleteValue("PokerClock", false);
                    }
                }
                autoStartItem.Checked = enable;
                tray.ShowBalloonTip(2000, "PokerClock",
                    enable ? "已设置为开机自动启动。" : "已取消开机自动启动。", ToolTipIcon.Info);
            }
            catch (Exception ex)
            {
                ShowError("设置开机启动失败：\r\n" + ex.Message);
            }
        }

        private static bool IsAutoStartEnabled()
        {
            try
            {
                using (RegistryKey key = Registry.CurrentUser.OpenSubKey(
                    @"Software\Microsoft\Windows\CurrentVersion\Run", false))
                {
                    return key != null && key.GetValue("PokerClock") != null;
                }
            }
            catch (Exception)
            {
                return false;
            }
        }

        private void ExitApplication()
        {
            stateTimer.Stop();
            StopServer();
            tray.Visible = false;
            tray.Dispose();
            CloseLog();
            ExitThread();
        }

        private void OpenLog()
        {
            try
            {
                if (File.Exists(env.LogPath) && new FileInfo(env.LogPath).Length > 5 * 1024 * 1024)
                {
                    string oldPath = env.LogPath + ".1";
                    if (File.Exists(oldPath))
                    {
                        File.Delete(oldPath);
                    }
                    File.Move(env.LogPath, oldPath);
                }
                FileStream stream = new FileStream(env.LogPath, FileMode.Append, FileAccess.Write, FileShare.ReadWrite);
                logWriter = new StreamWriter(stream, new UTF8Encoding(false));
                logWriter.AutoFlush = true;
            }
            catch (Exception)
            {
                logWriter = null;
            }
        }

        private void AppendSection(string message)
        {
            AppendLog("========== " + message + " ==========");
        }

        private void AppendLog(string message)
        {
            lock (logLock)
            {
                if (logWriter == null)
                {
                    return;
                }
                try
                {
                    logWriter.WriteLine(DateTime.Now.ToString("yyyy-MM-dd HH:mm:ss") + "  " + message);
                }
                catch (Exception)
                {
                }
            }
        }

        private void CloseLog()
        {
            lock (logLock)
            {
                if (logWriter != null)
                {
                    try
                    {
                        logWriter.Flush();
                        logWriter.Close();
                    }
                    catch (Exception)
                    {
                    }
                    logWriter = null;
                }
            }
        }

        private void ShowError(string message)
        {
            MessageBox.Show(message, "PokerClock", MessageBoxButtons.OK, MessageBoxIcon.Error);
        }

        protected override void Dispose(bool disposing)
        {
            if (disposing)
            {
                if (stateTimer != null)
                {
                    stateTimer.Dispose();
                }
                if (tray != null)
                {
                    tray.Visible = false;
                    tray.Dispose();
                }
                CloseLog();
            }
            base.Dispose(disposing);
        }
    }
}
