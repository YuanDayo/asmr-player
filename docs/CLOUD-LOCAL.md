# 本地与云端：文件边界 · 每次更新上传

一句话：**云端只放「换一台设备 clone 下来就能继续开发」的东西；本地产物留在本机，不进仓库。**
两边混在一起是此前「换个设备就对不上」的根源，这份文档把边界钉死，并给出每次更新上传的一键入口。

> 应用内的「本地 / 云端」是另一回事：本地 = 本机曲库与应用数据（`settings.rootPath` + `filesDir`），
> 云端 = DLsite / asmr.one 的在线检索。跨手机迁移**本地**数据用「设置 → 备份与恢复 → 一键换机」
> （见 `docs/ARCHITECTURE.md` 的换机一节），只搬设置与清单的小文件用「导出备份 / 导入备份」。

---

## 1. 云端（进 git，push 到 `origin/main` 后所有设备可见）

| 内容 | 位置 | 说明 |
|---|---|---|
| 应用源码与资源 | `app/src/**`、`app/build.gradle.kts`、`gradle/**` | 全部代码，含单元测试 `app/src/test/**` |
| 构建脚本与校验脚本 | `scripts/**`（含本轮的 `sync_cloud.sh`） | 发布、门禁、模拟器验证脚本 |
| 规则与协作文档 | `AGENTS.md`、`HANDOVER.md`、`docs/**`、`README.md` | AI 上手、架构、UI 规范、机器配置 |
| 版本与更新日志 | `version.json`、`CHANGELOG.md`、`app/src/main/assets/CHANGELOG.md` | 版本号唯一来源仍是 `app/build.gradle.kts` |
| CI / 发布流程 | `.github/workflows/**` | 校验与发布 |
| 忽略规则 | `.gitignore` | 就是这份边界的执行者 |

判断标准只有一条：**「另一台设备仅凭 `git clone` + 按 `docs/MACHINE-SETUP.md` 配好环境，能不能继续开发？」
能 → 云端；不能或不必要 → 本地。**

## 2. 本地（不进仓库，每台设备 / 每个开发者各自持有）

| 内容 | 位置 | 为什么不入库 |
|---|---|---|
| AI 工作日志 / 项目记忆 | `.workbuddy/` | 每台机器自己的会话记录与本地路径，跨设备无意义 |
| 模拟器验收截图 / 界面树 | `.verify/` | 动辄几百 MB、一次性产物；验收结论写进 `HANDOVER.md` / 提交信息即可 |
| 临时抓取、试验脚本、中间文件 | `.tmp/` | 临时 |
| 构建产物与缓存 | `build/`、`app/build/`、`.gradle/`、`.kotlin/`、`*.apk` | 可由源码重建；APK 走 CI 发布通道 |
| 签名密钥与口令 | `keystore.properties`、`*.jks`、`*.keystore` | 只在本机与 GitHub Secrets，见 `docs/SECURITY.md` |
| 本机 SDK / IDE 配置 | `local.properties`、`.idea/` | 路径与本机环境绑定 |
| Gradle 依赖缓存、Android SDK | `GRADLE_USER_HOME`、`ANDROID_HOME` | 几个 GB，新机自行下载 |

这些路径都已在 `.gitignore` 里；**不要用 `git add -f` 强行塞进云端**。
本地需要长期保留的内容（结论、决策、踩坑）写进 `docs/*.md` 或 `HANDOVER.md` —— 文档是云端的。

## 3. 每次更新：上传到云端（`scripts/sync_cloud.sh`）

每完成一次更新（修 bug / 新功能 / 文档变更）就上传一次，让其他设备 `git pull` 即可接手：

```bash
# 在仓库根目录（Git Bash / bash）
./scripts/sync_cloud.sh "feat(player): 伴睡模式左上角不再与全局出口重叠"
# 只看看会提交什么，不真的提交 / 推送
./scripts/sync_cloud.sh "chore: 说明" --dry-run
```

脚本做的事（缺一步都会让多设备状态分叉）：

1. 确认当前在 `main` 分支（云端协同以 `main` 为准，不在别的分支上推）；
2. `git add -A`，由 `.gitignore` 拦住本地文件；
3. **本地文件守卫**：如果暂存区里仍出现 `.workbuddy/`、`.verify/`、`.tmp/`、`keystore.properties`、
   `*.apk` / `*.aab` / `*.jks` / `*.keystore`、`local.properties`，立即从暂存区撤回并中止；
4. 没有改动则提示「没有需要上传的云端改动」并退出；
5. `git commit -m "<你的提交信息>"`；
6. `git pull --rebase origin main`（先吸收其他设备已上传的提交），再 `git push origin main`；
7. 打印最新提交，确认上传成功。

上线 / 发版另有流程（`docs/RELEASE-SPEC.md`、`AGENTS.md`），`sync_cloud.sh` 只负责「代码与文档同步」，不代替发版。

### 推送失败时

- **网络 / 凭据问题**：`git push` 会提示认证失败；本机的推送凭据（PAT / GitHub 登录）每台机器各配各的，不入库。
- **远端有本地没有的提交**：脚本已自动 `pull --rebase`；若有冲突，脚本会停下，按 git 提示解决后重新运行。
- **提交粒度**：按 `AGENTS.md` 第 8 条，版本号 / CHANGELOG / README / CI 变更分开发提交，不要把一堆不相关改动塞进一次上传。

## 4. 换到另一台设备继续开发

1. `git clone https://github.com/YuanDayo/asmr-player.git`（已有仓库就 `git pull --rebase origin main`）；
2. 按 `docs/MACHINE-SETUP.md` 装 JDK 17 / Android SDK / Git / Python，首次构建联网拉一次依赖；
3. 签名密钥与推送凭据各自配置，**不从旧机拷贝 `.workbuddy/`、`.verify/`、缓存目录**；
4. 先读 `AGENTS.md` → `HANDOVER.md`（最新结论）→ 需要时再查对应 `docs/`；
5. 改完立刻 `./scripts/sync_cloud.sh "<提交信息>"` 上传，下一台设备 `git pull` 即可接力。

## 5. 自检清单（上传前 10 秒）

- `git status --short` 里只应出现「被修改 / 新增的业务文件」；`.workbuddy/`、`.verify/`、`.tmp/` 不应出现
  （它们已被忽略，连未跟踪提示都不该有）。
- `git status --ignored --short | head` 能看到 `.workbuddy/`、`.verify/`、`.tmp/`、`build/` 等 → 边界生效。
- 一次上传只对应一件事；提交信息写「改了什么 + 为什么」。
