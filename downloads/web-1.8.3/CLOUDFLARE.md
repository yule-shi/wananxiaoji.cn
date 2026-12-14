# Cloudflare Pages · 1.8.3

[日常版](https://wananxiaoji.pages.dev/) · [校园体验](https://wananxiaoji.pages.dev/campus)

现有项目使用直接上传，无须关联仓库。请使用下方 r2 包，修复校园体验页在启用离线缓存后无法打开的问题。早期压缩包仅作存档。

新项目可用以下两种方式，选择其一。

- GitHub 自动部署选 yule-shi/wananxiaoji.cn 的 gh-pages 分支。根目录为仓库根，框架 None，不需要编译，输出目录为 /。仅部署生产分支，关闭其他分支的预览。请勿从 main 发布整个下载目录。
- 手动部署在 Cloudflare Pages 的 Direct Upload 中选择 [wanan-cloudflare-1.8.3-r2.zip](wanan-cloudflare-1.8.3-r2.zip)，无需解压。此类项目不能直接切换成 Git 集成项目。

压缩包 SHA-256 为 a00e43690e67b82b513c61790786664a8d9b24d0a0596198d7b24512b62b724f。仅包含公开页面资源和静态响应头。不需要环境变量或学校账户。不要开启访问分析、第三方脚本或 HTML 重写。普通 pages.dev 地址不保证中国大陆可用。

切换域名前请从原站设置导出 .wnj 加密备份。新站的浏览器存储独立，请先确认恢复成功再处理旧站数据。
