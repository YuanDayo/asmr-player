# 阶段 0 实测结论：asmr.one 与 DLsite 云端接入（2026-12-26）

> 范围：对应《Kiite Player 深度接入 DLsite 与 asmr.one 计划书》阶段 0（§4.5 必测项）
> 环境：Windows PC，FlClash 系统代理 `127.0.0.1:7890`；真机 `HBX4C19B28008294`（Android 12，应用内未做接口探测）
> 登录态来源：用户本机 Edge（`Default` 配置）已登录 asmr.one 正式账号与 DLsite 账号；通过 CDP 在页面上下文内发起同源只读请求，未复制或落盘 Cookie
> 结论口径：只写本次真实观察到的结果；未验证项列入「仍待验证」，不当作已确认契约
> 脱敏 fixture：`app/src/test/resources/fixtures/stage0/`

---

## 1. 环境与连通性

| 项目 | 结果 |
|---|---|
| 代理 | FlClash 系统代理 `127.0.0.1:7890`（HTTP 与 HTTPS 均可用；curl 需 `--ssl-no-revoke`，Python/Edge 正常） |
| asmr.one 四个镜像 `/api/health` | 全部 200 返回 `OK`：`api.asmr.one` 0.50s、`api.asmr-100.com` 0.47s、`api.asmr-200.com` 0.47s、`api.asmr-300.com` 1.05s |
| DLsite 公开页 | `www.dlsite.com/maniax/`、`/maniax/new/`、`/maniax/ranking/`、`/maniax/works/discount/` 均 200 |
| Play | `play.dlsite.com/api/authorize` 已登录 200 且 `customer_id` 非空；本次未触发 `cf-mitigated: challenge` |
| 真机 | ADB 设备在线；本轮接口探针在 PC 侧完成（代理只在 PC 上），真机应用内探针待做 |

> 注意：asmr.one 网页端当前使用的 API 基址是 `https://api.asmr-200.com`（页面 `preconnect` 与网络请求均指向该域）；登录态 JWT 放在 `www.asmr.one` 的 `localStorage["jwt-token"]`，值为 `__q_strn|<JWT>` 形式（读取时需去掉 `__q_strn|` 前缀，原值 278 字符，真实 JWT 269 字符）。

---

## 2. asmr.one 实测结果

### 2.1 认证

| 项目 | 结果 |
|---|---|
| `POST /api/auth/me`（guest/guest） | 200；返回 `{token, user}`；`user` 含 `loggedIn`、`name`、`group`、`email`（探针已脱敏）、`recommenderUuid` |
| `GET /api/auth/me`（正式 JWT） | 200；`user` 字段：`email`、`group`、`loggedIn`、`name`、`recommenderUuid`；`loggedIn=true` |
| 正式请求头 | `Authorization: Bearer <JWT>`；网页端同时带 `Referer: https://www.asmr.one/` |
| 未登录 `/api/review` | 401 `{"error":"invalid token"}` |

结论：计划中的「统一只用请求头、JWT 不进 URL」与实测一致；客户端以 `Bearer` 调用正式接口可行。

### 2.2 列表 / 详情 / 推荐

| 接口 | 实测 |
|---|---|
| `GET /api/works?page=1&pageSize=12&order=dl_count&sort=desc&subtitle=0` | 200；结构 `{works, pagination}`；作品包含 `tags`（对象数组，含 `i18n` 与 `name`）、`release`、`review_count`、`rate_average_2dp`、`age_category_string`、`nsfw`、`has_subtitle`、`userRating`、`work_attributes`（含 `SOU`、`DLP` 等标记）等 |
| `GET /api/search/{keyword}` | 200；结构 `{works, pagination}`；示例关键词 `耳かき` |
| `GET /api/work/{id}` | 200；与列表字段相同，另含 `progress`、`userRating`、`review_text`、`updated_at`、`user_name` 等个人状态字段 |
| `GET /api/tags/`、`/api/circles/`、`/api/vas/` | 200；返回 JSON 数组；作品列表 `/api/tags/{id}/works`、`/api/circles/{id}/works`、`/api/vas/{uuid}/works` 均 200，结构同上 |
| `POST /api/recommender/popular` | **请求体只用 `{page,pageSize}` 即 200**；带上计划里写的 `subtitle:false`、`localSubtitledWorks:[]`、`withPlaylistStatus:[]` 会 **400**（校验报 `subtitle: Invalid value`） |
| `POST /api/recommender/recommend-for-user` | 正式 JWT：`{page,pageSize}` 200，返回 `{works, pagination}`（5 条）；加 `recommenderUuid` 也 200；guest token 该接口未成功 |
| `POST /api/recommender/item-neighbors` | `{page,pageSize,itemId}`：`itemId` 接受数字或数字字符串（`"RJ243448"` 形式 400）；对 guest 与正式账号，测试作品 `243448`、`1700554`、`1707990` 均返回 **200 且 `works: []`** |

实测示例作品 `243448` 的响应字段（精简）见 `fixtures/stage0/asmr/works.json`、`work_detail.json`。

### 2.3 文件树与媒体流

`GET /api/tracks/{workId}`（需 Bearer）返回 JSON 数组（顶层即目录数组，示例为 `mp3/`、`wav/` 两个文件夹）。音频节点实测字段：

`type=audio`、`title`、`hash`（如 `243448/51934`）、`mediaStreamUrl`、`mediaDownloadUrl`、`streamLowQualityUrl`（没有低码率时有空字符串）、`duration`（秒，浮点）、`size`（字节）、`work`、`workTitle`。

实测 URL 形态：

| 字段 | 主机 | 是否绝对 URL | 是否需要 Bearer | Range |
|---|---|---|---|---|
| `mediaStreamUrl` | `raw.kiko-play-niptan.one` | 是（跨域） | **否**（带/不带 Bearer 结果一致） | 206，`audio/mpeg` |
| `mediaDownloadUrl` | `raw.kiko-play-niptan.one` | 是（跨域） | 否 | 206 |
| `streamLowQualityUrl` | `fast.kiko-play-niptan.one` | 是（跨域） | 未单独复测（同为媒体 CDN 地址） | — |
| 回退 `GET /api/media/stream/{hash}`（如同源 API） | `api.asmr.one` → 302 到 CDN | API 相对路径 | **否**（无 Bearer 也 302） | 跟随 302 后 Range 可播 |
| `GET /api/media/{workId}/{path}` | — | — | — | 示例返回 400 |

结论：

- 媒体流是**跨域绝对 URL**，与计划中的「跨域绝不带 JWT」一致；且当前镜像不需要对 CDN 媒体附加任何鉴权头。
- `streamLowQualityUrl` 只有部分条目有（示例作品 `mp3/` 节点为空，`wav/` 节点提供 m4a 低码率流），因此省流模式需要按节点是否有 `streamLowQualityUrl` 判定，不能默认每个条目都有。
- 应优先 `mediaStreamUrl`，`mediaDownloadUrl` 仅作字幕 / 下载 / 探测，绝不作为默认播放地址（避免拿到下载端点）。
- `hash` 形如 `{workId}/{fileId}`；`/api/media/stream/{hash}` 可作为同源回退端点（302 到 CDN，无鉴权）。
- 没有观察到 302 需要剥离 Bearer 的情况（CDN 直链请求本身无需 Bearer/Cookie）。

### 2.4 正式账号：review / playlist

| 接口 | 实测 |
|---|---|
| `GET /api/review?page=1&pageSize=3&order=updated_at&sort=desc&filter=<marked\|listening\|listened\|replay\|postponed>` | 正式 JWT 下全部 200；结构 `{pagination, works}`；该账号 5 个过滤器结果均为 0 条（空数组） |
| 同上不带 filter | 200，结构 `{pagination, works}` |
| `GET /api/playlist/get-playlists?page=1&pageSize=96&filterBy=all` | 200；结构 `{pagination, playlists}`；playlist 对象字段：`created_at`、`description`、`id`、`latestWorkID`、`locale`、`mainCoverUrl`、`name`、`playback_count`、`privacy`、`updated_at`、`user_name`、`works_count` |
| 系统歌单枚举 | **确认** `__SYS_PLAYLIST_LIKED`（喜欢）与 `__SYS_PLAYLIST_MARKED`（想听）；LIKED 实测 `works_count=1` |
| `GET /api/playlist/get-work-exist-status-in-my-playlists?workID=243448` | 200；返回 playlist 对象数组（不只是布尔） |
| 同接口小写 `workId=243448` | **400** `{"errors":[{"msg":"Invalid value","param":"workID","location":"query"}],"error":"workID: Invalid value"}`；大小写必须严格为 `workID` |
| `GET /api/playlist/get-playlist-works?id={playlistId}&page=1&pageSize=3` | 200；结构 `{pagination, works}` |
| 写操作（喜欢 / 歌单加入移除 / 收听标记 / 评分 / PUT 单字段 null） | **未执行**：本轮只做只读探测，未改动用户真实账号；`review_text` 保持与加歌单/移除数组类型待测试账号验证 |

> 计划中的 `PUT /api/review` 单字段清除与歌单加入（RJ 字符串数组）/ 移除（数字数组）属于写操作，本轮未提交，需单独测试账号或用户明确同意；当前证据等级仍为「公开源码核实 / 待实测」。

---

## 3. DLsite Play 实测结果

### 3.1 会话与 Cookie 观察

在 `play.dlsite.com` 页面上下文读取（只记录名字，不记录值）：

- `.dlsite.com` 域：`__DLsite_SID`（HttpOnly）、`loginchecked`、`session_state`、`adultchecked` 等；
- `play.dlsite.com` 域：`play_session`（HttpOnly）、`_dd_s_v2`；
- `login.dlsite.com` 域：`XSRF-TOKEN`、`PHPSESSID` 等。

结论：`__DLsite_SID` 实际是 `.dlsite.com` 域的 Cookie，`play_session` 是进入 `play.dlsite.com` 后才出现的 HttpOnly Cookie。计划中「只把 `__DLsite_SID` 发给 `play.dlsite.com`」在客户端实现时仍成立（需从 WebView 的 `CookieManager` 读取 `.dlsite.com` Cookie 并提取 `__DLsite_SID`）；`play_session` 需要接受 `Set-Cookie` 或在 WebView 打开 Play 后用 CookieJar 维护。

### 3.2 接口实测（均在已登录状态下）

| 接口 | 实测结果 |
|---|---|
| `GET /api/authorize` | 200，`application/json`；字段：`account_id`、`customer_id`（非空）、`production_id`、`admin_id`、`is_super_user`、`login_id`、`created_at`、`can_use_manga_translation`；本次未触发 `cf-mitigated` |
| `GET /api/v4/content/count?last=0` | 200；`{user:4, production:0, page_limit:1000, concurrency:6}` |
| `GET /api/v4/content/sales?last=0` | 200；顶层是**数组**，元素 `{workno, sales_date}`（示例账号 4 条）；`last` 必须为整数（字符串 400 `validation.integer`）；`last=0/1/2/4` 在只有 4 条时都返回完整 4 条，游标分页行为需在 >100 条账号再验证 |
| `POST /api/v4/content/works` | 请求体 `{"worknos":["RJ...","VJ..."]}`；200；结构 `{works:[...]}`；作品字段：`workno`、`work_type`（实测有 `SOU` 音声与 `MNG` 漫画）、`app_type`（`sound` / `library`）、`playable`、`downloadable`、`encodable`、`file_type`、`play_encode_type`（实测 `play_viewer`）、`entitlement_type`、`has_pc_download_content`、`has_sp_download_content`、`pc_file_size`、`sp_file_size`、`age`、`name`（按 locale 的字典）、`maker`、`genre_ids`、`tags`、`images`、`series`、`release_date`、`site_id`、`is_community_translation` 等 |
| `POST /api/v3/content/works`（数组或 worknos 对象） | **404**（当前 Play 域没有该路由）；计划中的「v3 兼容回退」不可用，v4 为唯一可用接口 |
| `GET /api/ignore` | 200；`{works: []}` |
| `POST /api/v3/genres` | 请求体 `{"genre_ids":[...]}`；200；结构 `{genres:[{id, category_id, sort, name:{locale:...}, ...}], categories:[...]}`；v3 genres 仍可用 |
| `GET /api/v4/download/sign/url?workno={CODE}` | 200；`{url, params, expires}`；`url` 为 `https://play.dl.dlsite.com/content/work/doujin/RJ01689000/RJ01688387/`（以 `/` 结尾）；`params` 是对象，键为 `Key-Pair-Id`、`Policy`、`Signature`（CloudFront 签名）；`expires` 实测为 ISO 8601 字符串 `2026-12-27T03:11:13+09:00`，**不是秒级时间戳/相对秒数**，解析时仍需容错两种格式 |
| `GET {url}ziptree.json?{urlencode(params)}` | 200；无需 Cookie；顶层字段：`version`、`workno`、`revision`、`hash`、`updated_at`、`tree`、`playfile` |

### 3.3 ziptree / playfile 结构（实测两个已购音声）

`ziptree.json` 示例（`RJ01688387`，4 个 wav）：

- `tree` 为数组；文件夹 `{type:"folder", name, path, children:[...]}`，文件 `{type:"file", name, hashname}`（`hashname` 形如 `c0726311962edea0fbcd54147eb040c9.wav`）。
- `playfile` 是以 `hashname` 为 key 的对象：
  - 音频：`{type:"audio", length, size, audio:{optimized:{name, duration, bit_rate, length, size}}}`；流地址为 `{sign.url}optimized/{optimized.name}?v={revision}&{urlencode(params)}`。
  - 文本：`{type:"text", length, size, text:{optimized:{name, encoding:"UTF-8", length, size}}}`。
  - 图片 / PDF：`{type:"image", ..., image:{files, optimized}}`、`{type:"pdf", ..., pdf:{page}}`（本轮不做原生渲染）。

第二个已购音声（`RJ01752211`）包含 `MP3/`、`WAV/`、`无BGM/`、`赠品/`、`LRC字幕文件/` 等目录，共有 48 个 playfile 项：28 个 audio、4 个 text、2 个 pdf、14 个 image。

- 音频播放实测：从签名接口拿到的 `url` + `optimized/{name}?v={revision}&params`，在**不带任何 Cookie** 的情况下 `Range: bytes=0-1023` 返回 **206**，`content-range: bytes 0-1023/2168968`，`content-type: audio/mpeg`；不带签名的同一路径返回 403。
- 这证实「媒体请求零 Cookie、只带签名」可行，签名可在服务端/客户端直接拼在 URL 上。
- **字幕样本缺口与阶段 1 补充**：两个已购音声的 playfile 中只有普通文本（readme、说明、设定 txt），没有 `.lrc/.vtt/.srt/.json` 等字幕文件（`LRC字幕文件/` 目录里只有 `LRC文件使用说明.txt`）。阶段 1 通过第三方开源客户端（IwaraTool 测试 fixture）确认字幕结构：`playfile.<hash>.type="vtt"` → `vtt.optimized.name = "<hash>.json"`；`.json` 内容为 `{"webvtt":[{"start_time":"00:00:01.200","end_time":"00:00:03.400","subtitles":["一行目"]}]}`，`subtitles` 可为字符串或行数组、允许 `<v 青葉>` 标签。已固化 `fixtures/stage0/dlsite/play_subtitles_webvtt.json` 并用 `DlsiteSubtitleVtt.fromJson` 单测覆盖；待有字幕作品时再用真实响应复核。
- `expires` 是带 `+09:00` 的 ISO 时间；实现时应按 `OffsetDateTime` 解析并做「至少提前 120 秒视为过期」。

---

## 4. DLsite 商店公开接口与收藏页实测结果

### 4.1 公开接口

| 项目 | 实测 |
|---|---|
| 主页 / 新作 / 排行 / 折扣 | `https://www.dlsite.com/maniax/` 200；`/maniax/new/` 200；`/maniax/ranking/` 200；`/maniax/ranking/day?category=voice`、`/ranking/week?category=voice`、`/ranking/total?category=voice` 均 200；`/maniax/works/discount/` 200（169 个 RJ 编号） |
| 已失效/猜测路径 | `/maniax/sale/` 404；`/maniax/campaign/sale/` 301 到 `/campaign/closed`；主页中的 sale 链接带动态 `key=sale2026winter` 等，不适合硬编码 |
| `product.json?workno=RJ01688387` | 200；返回数组，首元素含 `age_category_string`、`discount`、`options`（含 `DLP`）、`file_type`、`is_dlsiteplay_work`、`is_sound_playable`、`trials` 等 |
| 公开试听字段 | `product.json` 的 `trials` 是 **ZIP 文件**（`//trial.dlsite.com/.../RJ01688387_trial.zip`），不是可直接播放的音频流；`movies` 为 `False`；未发现公开音频 sample URL 字段。计划中的「公开音频试听」需降级为官方页 / 无音频样本 |
| `product/info/ajax?product_id=...` | 200；返回以作品号为 key 的对象；含 `dlsiteplay_work`（**布尔**）、`work_type`、`price`、`official_price`、`discount_rate`、`is_discount`、`wishlist_count`、`dl_count`、`rate_average_2dp`、`rank` 等。批量 10/50/60/100 个编号均 200，分别返回 8/40/49/84 条（不存在的编号被省略）；建议每批 ≤50 并保留「部分缺失 = 正常」的处理 |
| `maniax/new` 分页 | 新作页 HTML 中 `n_worklist` 有 275 处，但未发现 `global_pagination`、`data-value`、`page/2` 或「もっと見る」链接；`/maniax/new/=/page/2` 返回与第一页相同的第一条编号。新作页的翻页机制（推测 Vue 客户端加载）待后续单独确认 |
| 排行页分页 | `ranking/day?category=voice` 页面包含 `table#ranking_table.ranking_worklist`，实测 100 个 `<tr>`（单页）；`?sort=sale` 等变体存在 |
| 折扣页 | `/maniax/works/discount/` 工作项 `li.search_result_img_box_inner`，有 `data-value` 分页数字（2/3/4/5…2764，说明页数很大），但未确认翻页 URL 的具体格式；`=/page/2` 形式返回了不同首位作品，需 fixture 验证 |

### 4.2 收藏页（wishlist）现状

- 未登录访问 `/maniax/mypage/wishlist/` 会 302 到 `https://www.dlsite.com/maniax/regist/user/=/_query/https%3A%2F%2Fwww.dlsite.com%2Fmaniax%2Fmypage%2Fwishlist`（登录页）。
- 已登录访问 `/maniax/mypage/wishlist/` 200，标题「收藏夹 | DLsite 同人 - R18」；页面包含 `#wishlist`、`#wishlist_work._wishlist_work_list`、`ul.n_worklist`、`li.search_result_img_box_inner`。
- **当前实际 DOM 与计划书 §4.4 的选择器不一致**：本次页面没有 `table.n_worklist`、`tr._favorite_item`、`a._folder_name`。实际单项结构（已存 fixture `wishlist_worklist.html`）：
  - 容器：`ul.n_worklist > li.search_result_img_box_inner > div.work_wrap > dl.work_img_main`
  - 封面链接：`dt.search_img.work_thumb > a.thumbnail-with-popup[href*="/work/=/product_id/RJ...html"]`
  - 分类：`dd.work_category.type_...`；文件夹：`dd.folder_name_wrap`（未分类时为空）；标题：`dd.work_name > div.multiline_truncate > a`；社团 / 作者：`dd.maker_name a`；价格：`dd.work_price_wrap` 内 `span.work_price` / `span.strike`；评分：`dd.work_rating .star_rating`
  - 操作按钮：`div.operations button`（菜单含「移动至文件夹」「从收藏夹中删除」等，前端组件 `data-component="wishlist-item"`）
- 收藏页 URL 参数（实测链接形态）：
  - 折扣筛选：`/maniax/mypage/wishlist/=/discount/1/order/cstart_d`
  - 每页数量：`/maniax/mypage/wishlist/=/order/cstart_d/discount/1/per_page/30|50|100`
  - 在售 / 预告：`/maniax/mypage/wishlist/sale`、`/maniax/mypage/wishlist/announce`
  - 文件夹：`/maniax/mypage/wishlist/folder`；文件夹编辑：`/maniax/mypage/wishlist/folders`；页面顶部标签显示「未分类 (1)」
  - 筛选表单为 GET `/maniax/mypage/wishlist`，含 `item_id`、`searchword`、`sort`、`work_type[]`、`matome` 等字段；页面中**没有** `_token`/csrf token 的 input 或 meta。
- 当前登录账号的收藏数为 1（`RJ01688387`），无分页器出现；多页（>100）行为待后续账号/压力测试。
- 写操作未执行；从页面引用的前端 JS 中仅看到菜单组件与通知设置接口的片段（`/{site}/mypage/wishlist/ajax/=/wishno/{wishNo}/productid/{productId}/action/info`，带 `X-CSRF-Token`），**未确认**收藏新增 / 取消的官方写入端点，仍按计划只做只读 + WebView 兜底。

---

## 5. 与计划书的主要修正（实施时按此为准）

1. asmr.one recommender 请求体：`popular` 只传 `{page,pageSize}`；`recommend-for-user` 同；不要附加 `subtitle` 字段。`item-neighbors` 实测返回空列表，首期不依赖它做相似推荐（或接入前再查）。
2. asmr.one 媒体流：`mediaStreamUrl` 是指向 `raw.kiko-play-niptan.one` 的跨域绝对 URL，**无需任何鉴权头**，Range 206；`streamLowQualityUrl` 仅部分条目存在（`wav/` 条目的 m4a）；`/api/media/stream/{hash}` 可作为无鉴权 302 回退。
3. asmr.one 正式账号 `localStorage` JWT 带 `__q_strn|` 包装（仅网页端现象，客户端不适用）；接口参数 `workID` 大小写敏感。
4. Play `sign/url` 的 `expires` 是 ISO 8601 字符串（带时区，如 `2026-12-27T03:11:13+09:00`）；`ziptree.json` 的签名参数是 CloudFront 的 `Key-Pair-Id`/`Policy`/`Signature`（dict），直接 `urlencode` 追加到 `ziptree.json?` 可用；媒体请求不需要 Cookie；`play.dl.dlsite.com` 上不带签名返回 403。
5. Play `v4/content/works` 返回 `{works:[...]}`，字段是 `playable`/`work_type`/`app_type` 等，不含 `dlsiteplay_work`；`v3/content/works` 已 404，不做该回退；`v3/genres` 仍可用。
6. Play 收藏 / 授权相关：`__DLsite_SID` 是 `.dlsite.com` 域 Cookie（HttpOnly），`play_session` 在 `play.dlsite.com`；未遇到 CF challenge，但保留 `cf-mitigated` 处理。
7. DLsite 收藏页选择器需改为 2026-12 实测的 `ul.n_worklist > li.search_result_img_box_inner` 等结构；`table.n_worklist` / `tr._favorite_item` / `a._folder_name` 已不适用。
8. DLsite 公开试听：`product.json` 的 `trials` 为 ZIP 下载，不是音频流；未购作品的音频试听入口应优先官方页，而不是假设存在公开音频 URL。
9. DLsite 新作页/折扣页的翻页机制尚未确认，首页楼层/探索首期先拉第一页，分页方案待阶段 4 前补 fixture。

---

## 6. 仍待验证 / 未执行项

- asmr.one 写操作：喜欢（`__SYS_PLAYLIST_LIKED`）、歌单加入（RJ 字符串数组）与移除（数字数组）、收听标记、评分、`PUT` 单字段置 `null` 是否保留 `review_text`、整行 `DELETE /api/review` 的边界 —— 需测试账号或用户明确授权，本轮未对真实账号写入。
- asmr.one `/api/recommender/item-neighbors` 为何返回空，待换接口参数/作品再确认。
- DLsite 收藏页多文件夹、>100 条分页、多账号的收藏写入/取消接口与 CSRF；本轮账号只有 1 条收藏，未触发分页。
- DLsite Play `sales` 的游标语义（>100 条账号）、代售/预告库存；CF challenge 路径 —— 当前已购音声不含字幕文件；字幕 `.json` WebVTT 结构已在阶段 1 按第三方开源 fixture 确认并覆盖单测（见 §4.3 补充），仍待真实有字幕作品响应复核。
- 真机应用内探针（阶段 1 前后的 debug 入口）：本机代理只在 PC 上，真机未联网探测。
- 计划书中的 `item-neighbors`、公开试听等接口在实施前需按下文修订。

---

## 7. 脱敏 fixture 清单（`app/src/test/resources/fixtures/stage0/`）

### asmr
- `auth_me_guest.json`：guest 登录响应（token 已替换为 `<REDACTED>`）
- `auth_me_user.json`：正式账号 `/api/auth/me`（name / email / recommenderUuid 已脱敏）
- `works.json`、`search.json`、`work_detail.json`、`tracks.json`：列表 / 搜索 / 详情 / 文件树（已裁剪条目数）
- `tags.json`、`circles.json`、`vas.json`：分类列表样本（已裁剪）
- `recommender_popular.json`、`recommend_for_user.json`、`recommender_neighbors.json`：推荐接口样本
- `review_list_sanitized.json`：`/api/review` 响应结构（字段与分页，无个人数据）
- `playlists_schema.json`：歌单列表结构、系统歌单枚举与字段键（用户歌单名已隐藏，系统歌单保留）

### dlsite
- `product_json.json`、`product_info_ajax.json`：商店详情 / 批量补全样本
- `maniax_new_items_sample.html`、`maniax_ranking_items_sample.html`、`maniax_discount_items_sample.html`：新作 / 排行 / 折扣列表条目选择器样本
- `wishlist_worklist.html`：已登录收藏页单个收藏项的真实 DOM（当前账号仅有 1 项；公开作品元数据）
- `play_authorize_shape.json`：`/api/authorize` 字段键与 `customer_id` 存在性（不存值）
- `play_count.json`、`play_sales.json`、`play_ignore.json`：Play v4 计数 / 销售批次 / 隐藏列表
- `play_works_v4.json`：Play v4 已购作品详情（`SOU` 与 `MNG` 样本，公开元数据）
- `play_sign_url_shape.json`：签名接口返回键、URL 主机/路径前缀、`params` 键名与 `expires`（不含签名值）
- `play_ziptree_sanitized.json`、`play_ziptree_2_sanitized.json`：ziptree / playfile 结构样本（已裁剪文件数）
- `play_genres_v3.json`：v3 genres 映射样本

所有 fixture 已扫描确认不含 Cookie、`Authorization`、`__DLsite_SID`、`play_session`、`customer_id`、邮箱、昵称或签名值。
