# 晚安小记 2.0.2-cn（132）

[安卓原签名 APK](./Wanan-2.0.2-cn-132.apk) · [Windows x64 小组件](./Wanan-Widget-132-Windows-x64.zip) · [源码](./Wanan-2.0.2-cn-132-source.zip)

手机直接覆盖安装。电脑先退出托盘中的旧版，完整解压，运行 WananWidget.exe。沿用原配对口令与本机数据。请勿把口令、真实日程、订阅地址、签名私钥或个人配置上传到仓库。

## 更新

- 松果年轮按已发放奖励绘制。点选或拖动查看日期和来源，支持跳到第一颗、上一颗、下一颗和最新一颗。按时收尾的大松果沿用手机的可选试验，按夜去重。过去缺少奖励记录的日子无法还原。
- 两端默认是横向小窝和两条待办。Windows 点「全部」或右击小窝展开，安卓点「全部」进入待办。可加随手记、编辑做的时间与选填的截止时间、完成或撤回。收尾时可给原任务留一句接续，不自动推迟截止时间。点击「准备睡了」后，当晚收尾状态参与配对同步，北京时间 05:00 换日。不会把电脑点击写成手机入睡记录。作息目标不跨端传输，电脑收尾时间默认 23:00，可自行修改。
- 手机在校园连接中登录交圕后，前台自动检查已授权列表。可关闭「交圕登录后自动检查预约」。后台检查受独立开关、网络及系统调度约束。识别明确取消或连续两次完整列表中缺失的相同预约。登录过期需重新授权，列表不完整时保留旧记录。
- 口令配对在两端活跃时约每 2.4 秒检查一次，编辑后提前尝试发送，断线保留本地数据。手机后台检查需另行开启，系统可能延迟。旧服务和新版增量服务使用独立存储。留空服务地址仍使用原服务，原服务可用性和跨地区一致性未验证。

## 构建与验证

安卓需要 JDK 21、Node 24、Python 3、zip、Android SDK Platform 35 和 Build Tools 35。配置 ANDROID_HOME 后运行 bash build-07b.sh 可生成未签名 APK。发布签名材料不在仓库。
Windows 使用 .NET Framework 4.8 兼容编译器，源文件为 work/win_widget_194/src/WananWidget.cs。编译为 x64 winexe，引用 System、System.Core、System.Drawing、System.Windows.Forms、System.Web.Extensions、System.Security、System.Xml 和同版 Microsoft.Web.WebView2.Core 与 WinForms 程序集。部署时保留便携包中的 WebView2 文件、许可、图标和 ui 目录。

基础回归执行 bash qa/check.sh。安装 Playwright 并指定 CHROME_BIN 后，在 work/android-app 执行 node tests/release132.cjs 及 node tests/card05-two-device-sync.cjs。后者的 SDK、ECJ 和 JSON 测试路径见文件开头。原口令通道通过双端模拟测试，覆盖离线新增、撤回、并发完成、冲突重试和删除。交圕样例覆盖取消状态、空白列表、跨年时间、备注保留。尚未在真实校园登录、小米桌面或 Windows 系统上实测。

## 可选增量服务

realtime/worker.mjs 使用每个配对房间独立的 SQLite Durable Object，逐项保存加密记录，按版本读取变化，写入版本冲突时重新合并。无明文账号、口令、私钥或个人日程。运行 node realtime/test.mjs 可测试 SQLite 事务和增量响应。已通过本地 Miniflare 的安卓 Java 与 Windows 页面互通测试及 Wrangler 部署预检。此发布不代表 Cloudflare 生产服务已经上线。

在已授权的 Cloudflare 免费计划中进入 realtime 目录，核对 wrangler.toml 后可用 npx wrangler deploy 部署。不要覆盖同名的其他项目。两端配置同一可信的 HTTPS workers.dev 根地址后才启用。建议先完成旧端同步并保留原设备记录，切换后由设备将本地任务合并到新房间。未设置付费资源，免费额度耗尽可能中断服务。
