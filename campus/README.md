# 晚安小记 · 校园体验 0.1.0

[手机直接试用](https://wanan-xiaoji-zz.tewksburyleason461.chatgpt.site/campus) · [日常版网页](https://wanan-xiaoji-zz.tewksburyleason461.chatgpt.site/)

独立学生项目，未获学校官方认证。校测包 cn.wananxiaoji.campus 与 1.8.0 独立。只验证一次核对和收尾体验。无账户、无联网权限、不读手机的系统日历、无使用情况授权、无 SDK 统计、无后台同步、无应用凭据、无 AI。网页托管方可能记录访问日志。点学校链接会离开页面或调用系统浏览器，在学校网站登录。建议先核实域名，勿给项目成员发任何账号、截图、个人订阅链接或个人文件。

## 手机使用

1. 可以直接试一份虚构日历。也可选择自己已有的 .ics 文件，或仅按官方记录手动选一个类型及时间。
2. 在系统浏览器进入交大 Canvas → 日历 → 日历源（Calendar Feed）→ 点击查看日历源。若可下载，回到这里选择「文件」中下载的 .ics。找不到侧栏可切换桌面版网页。若跳转到订阅或学校未开放，选择手动核对，不需要复制链接。个人 To Do 不包含在 Canvas 日历源。详情见 [Canvas 指南](https://community.instructure.com/en/en/kb/articles/662804-how-do-i-view-the-calendar-ical-feed-to-import-and-subscribe-to-an-external-calendar)。
3. 只选择自己的文件，在本机临时解析。校测版选取从现在到第 14 个自然日结束的前 40 条，最大 1 MiB。只支持带时间的单次事件。UTC 转北京时间，无时区按北京时间理解，其他未支持的时区、重复规则、取消、重复 UID 和不明确时间跳过。显示日历的 DTSTART，可能并非截止时间。部分标题关键词只用于猜测类型，不显示标题。对照官方记录确认或修改后才用于预览。优先以学校记录为准。
4. 课程只用于判断明天 08 点这一小时的课。核对作业、预约或考试后选择阻碍和动作，预览今晚的文案，不发送提醒。反馈自愿选填，预览不包含标题和时间。只在本人决定后手动转述。刷新、清空或退出销毁会话，切到后台满约 5 分钟返回也会重置。清空不删除原下载文件，也不能撤回自己发出的消息。
5. [日常网页版](https://wanan-xiaoji-zz.tewksburyleason461.chatgpt.site/) 的「待办 → 导入」独立运行。可选 2 MB 以内日历，最多预览 200 条未来约一年事项，支持明确时间的 VEVENT 和有 DUE 的 VTODO。仅勾选确认的标题与时间等待办字段保存到浏览器，原始日历不提交给项目组。相同标题和时刻去重。改期或取消需手动处理旧记录。公共设备请仅用校测版。

## 构建与检查

- 本目录是独立校测版源码。Python 3 运行 python3 assemble.py 生成 campus.html 和 Android 内置页面。node tests/check.cjs 检查合成数据。
- Android 8 及以上。使用 JDK 21、Android 35 platform/build-tools、ECJ 及 zip。设置 ANDROID_JAR、BUILD_TOOLS、ECJ_JAR、SIGNING_KEYSTORE、SIGNING_ALIAS、SIGNING_PASSWORD_FILE 的本地路径或别名，使用自己的签名材料。执行 bash build.sh /绝对路径/wanan-campus.apk。私钥不随源码分发。
- 压缩包内 daily-web 是原日常网页的独立源码副本，执行 npm ci && npm run build，在相邻 wanan-web180/dist 生成日常页。把 campus.html 和日常页图标、清单文件放进同一个 dist 目录。该页面不装入 APK。测试两版解析器可在 campus 目录运行 node tests/check.cjs ../daily-web/src/components/sleep-app/DailyCalendar.js。
- 校测版沿用晚安小记的刺猬图形。日常版的来源见压缩包中的第三方声明。公开供核对，第三方材料保留各自权利和许可。

验证边界：已用合成数据测试解析器和浏览器交互、核查 APK 签名与权限。未使用学生账号、未获学校接口密钥、未做真机完整测试。没有验证 jAccount 登录、学校实际日历下载、真机文件选择器或后台同步。本版本不替代学校正式通知。
